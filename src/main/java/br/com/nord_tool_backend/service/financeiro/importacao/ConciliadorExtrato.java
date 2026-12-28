package br.com.nord_tool_backend.service.financeiro.importacao;

import br.com.nord_tool_backend.domain.FinanceiroLancamento;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Confere cada movimentação do extrato contra o que já está lançado, como um contador (SPEC-39 E13, P11).
 * Mesmo tipo e mesmo valor, de 5 dias antes a 3 depois da data do banco:
 * <ul>
 *   <li>REPETIDA: a mesma linha de outro extrato da mesma conta (descrição parecida), com até 1 dia de diferença;</li>
 *   <li>JA_LANCADA: um lançamento manual ou de recorrência (sem importação), o mais perto da data, que combina com a
 *   movimentação pela descrição (ou pelo nome da categoria, se o manual não tem descrição) ou pela categoria provável;</li>
 *   <li>PARECIDA: outro no mesmo valor e data próxima que não combina — entra marcado "Revisar", porque some nada é
 *   pior do que sobrar um para apagar;</li>
 *   <li>NOVA: nada parecido.</li>
 * </ul>
 * Cada lançamento existente casa com uma movimentação só. Os da importação em curso não entram na lista, então duas
 * linhas iguais do mesmo extrato (duas compras iguais) entram as duas.
 */
public final class ConciliadorExtrato {

    public enum Resultado { NOVA, REPETIDA, JA_LANCADA, PARECIDA }

    public record Casamento(Resultado resultado, FinanceiroLancamento existente) {
        static Casamento nova() {
            return new Casamento(Resultado.NOVA, null);
        }
    }

    static final int DIAS_ANTES = 5;
    static final int DIAS_DEPOIS = 3;
    private static final double PARECIDA_O_BASTANTE = 0.6;
    private static final double COMBINA_COM_MANUAL = 0.5;
    /** Palavras que todo extrato repete e não dizem de quem é o gasto. */
    private static final Set<String> GENERICAS = Set.of("compra", "compras", "cartao", "credito", "debito", "pix", "enviado",
            "enviada", "recebido", "recebida", "pagamento", "pagto", "pgto", "pag", "transferencia", "transf", "ted", "doc", "de", "da",
            "do", "das", "dos", "para", "em", "no", "na", "com", "elo", "visa", "master", "mastercard", "nacional", "internacional");

    private final List<FinanceiroLancamento> existentes;
    private final Set<Long> usados = new HashSet<>();

    public ConciliadorExtrato(List<FinanceiroLancamento> existentes) {
        this.existentes = existentes == null ? List.of() : existentes;
    }

    /** Os lançamentos que já existiam no período (para parear transferência, E14). */
    public List<FinanceiroLancamento> existentes() {
        return existentes;
    }

    /** O período a buscar no banco para um extrato de {@code inicio} a {@code fim}. */
    public static LocalDate inicioDaBusca(LocalDate inicio) {
        return inicio.minusDays(DIAS_ANTES);
    }

    public static LocalDate fimDaBusca(LocalDate fim) {
        return fim.plusDays(DIAS_DEPOIS);
    }

    /** {@code categoriaProvavel}: a categoria que a regra ou o dicionário dá para a movimentação (nula se nenhuma). */
    public Casamento conferir(MovimentoExtrato m, String conta, Long categoriaProvavel) {
        String tipo = m.entrada() ? "ENTRADA" : "SAIDA";
        List<FinanceiroLancamento> mesmos = existentes.stream()
                .filter(l -> !usados.contains(l.getId()) && tipo.equals(l.getCdTipo()) && l.getVlLancamento() != null
                        && l.getVlLancamento().compareTo(m.valor().abs()) == 0 && l.getDtLancamento() != null
                        && dentro(m.data(), l.getDtLancamento()))
                .toList();
        if (mesmos.isEmpty()) return Casamento.nova();
        Comparator<FinanceiroLancamento> maisPerto = Comparator
                .comparingLong((FinanceiroLancamento l) -> Math.abs(ChronoUnit.DAYS.between(m.data(), l.getDtLancamento())))
                .thenComparing(l -> -similaridade(m.descricao(), l.getDsLancamento()));
        Optional<FinanceiroLancamento> repetida = mesmos.stream()
                .filter(l -> l.getIdImportacao() != null && Math.abs(ChronoUnit.DAYS.between(m.data(), l.getDtLancamento())) <= 1)
                .filter(l -> mesmaConta(conta, l.getNmConta()) && similaridade(m.descricao(), l.getDsLancamento()) >= PARECIDA_O_BASTANTE)
                .min(maisPerto);
        if (repetida.isPresent()) return usar(Resultado.REPETIDA, repetida.get());
        Optional<FinanceiroLancamento> manual = mesmos.stream()
                .filter(l -> l.getIdImportacao() == null && !Boolean.TRUE.equals(l.getInTransferencia()) && combina(m, l, categoriaProvavel))
                .min(maisPerto);
        if (manual.isPresent()) return usar(Resultado.JA_LANCADA, manual.get());
        return mesmos.stream().filter(l -> !Boolean.TRUE.equals(l.getInTransferencia())).min(maisPerto)
                .map(l -> usar(Resultado.PARECIDA, l)).orElseGet(Casamento::nova);
    }

    /** Mercado de R$ 100 à mão não é o posto de R$ 100 do extrato: precisa combinar a descrição ou a categoria. */
    private static boolean combina(MovimentoExtrato m, FinanceiroLancamento manual, Long categoriaProvavel) {
        if (categoriaProvavel != null && categoriaProvavel.equals(manual.getIdCategoria())) return true;
        String descricao = CategorizadorExtrato.padrao(manual.getDsLancamento()).isEmpty() ? manual.getNmCategoria() : manual.getDsLancamento();
        return similaridade(m.descricao(), descricao) >= COMBINA_COM_MANUAL;
    }

    private Casamento usar(Resultado r, FinanceiroLancamento l) {
        usados.add(l.getId());
        return new Casamento(r, l);
    }

    /** O lançamento pode estar até 5 dias antes (manual feito na hora da compra) ou 3 depois da data do banco. */
    private static boolean dentro(LocalDate banco, LocalDate lancado) {
        long dias = ChronoUnit.DAYS.between(banco, lancado);
        return dias >= -DIAS_ANTES && dias <= DIAS_DEPOIS;
    }

    /** Conta sem nome (extratos antigos e manuais) é tratada como a mesma. */
    public static boolean mesmaConta(String a, String b) {
        String x = CategorizadorExtrato.padrao(a);
        String y = CategorizadorExtrato.padrao(b);
        return x.isEmpty() || y.isEmpty() || x.equals(y);
    }

    /**
     * Quanto das palavras da descrição mais curta aparece na outra (0 a 1), sem as palavras genéricas de extrato.
     * "MERCADO EXEMPLO" e "COMPRA CARTAO MERCADO EXEMPLO 0312" dão 1.
     */
    public static double similaridade(String a, String b) {
        Set<String> x = palavras(a);
        Set<String> y = palavras(b);
        if (x.isEmpty() || y.isEmpty()) return x.isEmpty() && y.isEmpty() && Objects.equals(CategorizadorExtrato.padrao(a), CategorizadorExtrato.padrao(b)) ? 1 : 0;
        Set<String> menor = x.size() <= y.size() ? x : y;
        Set<String> maior = menor == x ? y : x;
        long comuns = menor.stream().filter(maior::contains).count();
        return (double) comuns / menor.size();
    }

    private static Set<String> palavras(String texto) {
        return Arrays.stream(CategorizadorExtrato.padrao(texto).split(" "))
                .filter(p -> p.length() > 1 && !GENERICAS.contains(p)).collect(Collectors.toSet());
    }
}
