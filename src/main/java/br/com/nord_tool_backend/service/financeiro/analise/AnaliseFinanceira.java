package br.com.nord_tool_backend.service.financeiro.analise;

import br.com.nord_tool_backend.domain.FinanceiroLancamento;
import br.com.nord_tool_backend.domain.FinanceiroRecorrencia;
import br.com.nord_tool_backend.dto.FinanceiroAnaliseCategoriaDto;
import br.com.nord_tool_backend.dto.FinanceiroAnaliseDto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

/**
 * Análise do passado e gasto sugerido (SPEC-39 E09). Para cada categoria de saída: médias de 3 e 6 meses, mediana de
 * 6, tendência e meses fora da curva. O sugerido é a mediana de 6 meses (ou o que já está fixo na categoria, se for
 * maior). Se a soma passa das entradas menos a reserva, só a parte acima do fixo é cortada, pelo mesmo fator em todas as
 * categorias. O fixo nunca é cortado, então a soma só passa do limite quando o fixo sozinho já passa.
 */
public final class AnaliseFinanceira {

    public static final int MESES = 6;
    public static final BigDecimal RESERVA_PADRAO = BigDecimal.TEN;
    static final BigDecimal VARIACAO_TENDENCIA = new BigDecimal("0.10");
    static final BigDecimal FORA_DA_CURVA = new BigDecimal("0.50");
    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private AnaliseFinanceira() {
    }

    /**
     * @param historico lançamentos dos 6 meses antes de {@code competencia} (os de fora são ignorados)
     * @param recorrencias recorrências cadastradas (só as ativas na competência contam)
     * @param pcReserva percentual das entradas que fica guardado
     */
    public static FinanceiroAnaliseDto analisar(YearMonth competencia, List<FinanceiroLancamento> historico,
            List<FinanceiroRecorrencia> recorrencias, BigDecimal pcReserva) {
        YearMonth inicio = competencia.minusMonths(MESES);
        TreeSet<YearMonth> comDados = new TreeSet<>();
        Map<Long, String> nomes = new LinkedHashMap<>();
        Map<Long, Map<YearMonth, BigDecimal>> saidas = new LinkedHashMap<>();
        Map<YearMonth, BigDecimal> entradasPorMes = new LinkedHashMap<>();
        for (FinanceiroLancamento l : historico) {
            if (l.getDtLancamento() == null || l.getVlLancamento() == null || Boolean.TRUE.equals(l.getInTransferencia())) continue;
            YearMonth m = YearMonth.from(l.getDtLancamento());
            if (m.isBefore(inicio) || !m.isBefore(competencia)) continue;
            comDados.add(m);
            if ("ENTRADA".equals(l.getCdTipo())) {
                entradasPorMes.merge(m, l.getVlLancamento(), BigDecimal::add);
            } else if ("SAIDA".equals(l.getCdTipo()) && l.getIdCategoria() != null) {
                nomes.putIfAbsent(l.getIdCategoria(), l.getNmCategoria());
                saidas.computeIfAbsent(l.getIdCategoria(), k -> new LinkedHashMap<>()).merge(m, l.getVlLancamento(), BigDecimal::add);
            }
        }
        List<YearMonth> meses = new ArrayList<>(comDados);
        List<FinanceiroRecorrencia> ativas = recorrencias.stream().filter(r -> ativaEm(r, competencia)).toList();

        BigDecimal entradasFixas = soma(ativas.stream().filter(r -> "ENTRADA".equals(r.getCdTipo())).map(FinanceiroRecorrencia::getVlRecorrencia).toList());
        boolean porRecorrencia = entradasFixas.signum() > 0;
        BigDecimal entradas = porRecorrencia ? entradasFixas
                : meses.isEmpty() ? BigDecimal.ZERO : mediana(meses.stream().map(m -> entradasPorMes.getOrDefault(m, BigDecimal.ZERO)).toList());
        BigDecimal reserva = entradas.multiply(pcReserva).divide(CEM, 2, RoundingMode.HALF_UP);
        BigDecimal limite = entradas.subtract(reserva);

        List<FinanceiroAnaliseCategoriaDto> categorias = new ArrayList<>();
        for (Map.Entry<Long, Map<YearMonth, BigDecimal>> c : saidas.entrySet()) {
            List<BigDecimal> serie = meses.stream().map(m -> c.getValue().getOrDefault(m, BigDecimal.ZERO)).toList();
            BigDecimal mediana = mediana(serie);
            BigDecimal projetado = soma(ativas.stream().filter(r -> "SAIDA".equals(r.getCdTipo()) && c.getKey().equals(r.getIdCategoria()))
                    .map(FinanceiroRecorrencia::getVlRecorrencia).toList());
            categorias.add(new FinanceiroAnaliseCategoriaDto(c.getKey(), nomes.get(c.getKey()), media(ultimos(serie, 3)), media(serie), mediana,
                    tendencia(serie), foraDaCurva(meses, serie, mediana), projetado, mediana));
        }
        BigDecimal somaMedianas = soma(categorias.stream().map(FinanceiroAnaliseCategoriaDto::getVlMediana6).toList());
        BigDecimal fixo = soma(categorias.stream().map(FinanceiroAnaliseCategoriaDto::getVlProjetado).toList());
        BigDecimal variavel = soma(categorias.stream().map(AnaliseFinanceira::variavel).toList());
        BigDecimal fator = fixo.add(variavel).compareTo(limite) <= 0 || variavel.signum() == 0 ? BigDecimal.ONE
                : limite.subtract(fixo).max(BigDecimal.ZERO).divide(variavel, 4, RoundingMode.DOWN);
        for (FinanceiroAnaliseCategoriaDto c : categorias) {
            c.setVlSugerido(c.getVlProjetado().add(variavel(c).multiply(fator)).setScale(2, RoundingMode.DOWN));
        }
        categorias.sort(Comparator.comparing(FinanceiroAnaliseCategoriaDto::getVlSugerido, Comparator.reverseOrder())
                .thenComparing(FinanceiroAnaliseCategoriaDto::getNmCategoria, Comparator.nullsLast(Comparator.naturalOrder())));
        return new FinanceiroAnaliseDto(competencia.toString(), meses.size(), porRecorrencia ? "RECORRENCIAS" : "MEDIANA",
                entradas.setScale(2, RoundingMode.HALF_UP), pcReserva, reserva, limite.setScale(2, RoundingMode.HALF_UP),
                somaMedianas.setScale(2, RoundingMode.HALF_UP), fator,
                soma(categorias.stream().map(FinanceiroAnaliseCategoriaDto::getVlSugerido).toList()), categorias);
    }

    /** O que passa do fixo na mediana: é só essa parte que o fator corta. */
    private static BigDecimal variavel(FinanceiroAnaliseCategoriaDto c) {
        return c.getVlMediana6().subtract(c.getVlProjetado()).max(BigDecimal.ZERO);
    }

    static boolean ativaEm(FinanceiroRecorrencia r, YearMonth competencia) {
        if (Boolean.FALSE.equals(r.getInAtivo()) || r.getVlRecorrencia() == null) return false;
        LocalDate inicio = r.getDtInicio();
        LocalDate fim = r.getDtFim();
        return (inicio == null || !YearMonth.from(inicio).isAfter(competencia)) && (fim == null || !YearMonth.from(fim).isBefore(competencia));
    }

    static String tendencia(List<BigDecimal> serie) {
        if (serie.size() < 4) return "ESTAVEL";
        BigDecimal recente = media(ultimos(serie, 3));
        BigDecimal anterior = media(serie.subList(0, serie.size() - 3));
        if (anterior.signum() == 0) return recente.signum() > 0 ? "SUBINDO" : "ESTAVEL";
        BigDecimal variacao = recente.subtract(anterior).divide(anterior, 4, RoundingMode.HALF_UP);
        if (variacao.compareTo(VARIACAO_TENDENCIA) > 0) return "SUBINDO";
        if (variacao.compareTo(VARIACAO_TENDENCIA.negate()) < 0) return "CAINDO";
        return "ESTAVEL";
    }

    private static List<String> foraDaCurva(List<YearMonth> meses, List<BigDecimal> serie, BigDecimal mediana) {
        List<String> fora = new ArrayList<>();
        if (mediana.signum() == 0) return fora;
        BigDecimal limite = mediana.multiply(FORA_DA_CURVA);
        for (int i = 0; i < serie.size(); i++) {
            if (serie.get(i).subtract(mediana).abs().compareTo(limite) > 0) fora.add(meses.get(i).toString());
        }
        return fora;
    }

    private static List<BigDecimal> ultimos(List<BigDecimal> serie, int n) {
        return serie.subList(Math.max(0, serie.size() - n), serie.size());
    }

    static BigDecimal media(List<BigDecimal> valores) {
        if (valores.isEmpty()) return BigDecimal.ZERO.setScale(2);
        return soma(valores).divide(BigDecimal.valueOf(valores.size()), 2, RoundingMode.HALF_UP);
    }

    static BigDecimal mediana(List<BigDecimal> valores) {
        if (valores.isEmpty()) return BigDecimal.ZERO.setScale(2);
        List<BigDecimal> v = valores.stream().sorted().toList();
        int n = v.size();
        BigDecimal m = n % 2 == 1 ? v.get(n / 2) : v.get(n / 2 - 1).add(v.get(n / 2)).divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
        return m.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal soma(List<BigDecimal> valores) {
        return valores.stream().filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
    }
}
