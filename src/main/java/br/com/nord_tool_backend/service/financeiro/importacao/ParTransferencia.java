package br.com.nord_tool_backend.service.financeiro.importacao;

import br.com.nord_tool_backend.domain.FinanceiroLancamento;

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
 * Reconhece transferência entre contas da própria pessoa (SPEC-39 E14, P12): a saída numa conta e a entrada no
 * mesmo valor em outra, com até 3 dias de diferença, e os dois lados com cara de transferência (Pix, TED, DOC,
 * transferência, mesma titularidade, ou o nome da própria pessoa). Contas diferentes quer dizer nome de conta
 * diferente; se um dos extratos não tem nome, basta serem extratos diferentes. Cada lançamento entra em um par só.
 */
public final class ParTransferencia {

    static final int DIAS = 3;
    private static final List<String> PALAVRAS = List.of("pix", "ted", "doc", "transf", "transferencia", "mesma titularidade",
            "entre contas", "conta propria", "transferencia enviada", "transferencia recebida");

    private final List<FinanceiroLancamento> existentes;
    private final Set<String> nome;
    private final Set<Long> usados = new HashSet<>();

    /** {@code nomePessoa}: de quem é o extrato; o nome dela na descrição também indica transferência entre contas. */
    public ParTransferencia(List<FinanceiroLancamento> existentes, String nomePessoa) {
        this.existentes = existentes == null ? List.of() : existentes;
        this.nome = Arrays.stream(CategorizadorExtrato.padrao(nomePessoa).split(" ")).filter(p -> p.length() >= 3).collect(Collectors.toSet());
    }

    /** O outro lado de {@code novo} (já gravado, com id, tipo, conta e importação), se houver. */
    public Optional<FinanceiroLancamento> par(FinanceiroLancamento novo) {
        if (!pareceTransferencia(novo.getDsLancamento())) return Optional.empty();
        Optional<FinanceiroLancamento> achado = existentes.stream()
                .filter(l -> !usados.contains(l.getId()) && !Boolean.TRUE.equals(l.getInTransferencia()) && l.getIdImportacao() != null)
                .filter(l -> l.getCdTipo() != null && !l.getCdTipo().equals(novo.getCdTipo()))
                .filter(l -> l.getVlLancamento() != null && l.getVlLancamento().compareTo(novo.getVlLancamento()) == 0)
                .filter(l -> l.getDtLancamento() != null && Math.abs(ChronoUnit.DAYS.between(l.getDtLancamento(), novo.getDtLancamento())) <= DIAS)
                .filter(l -> outraConta(novo, l) && pareceTransferencia(l.getDsLancamento()))
                .min(Comparator.comparingLong(l -> Math.abs(ChronoUnit.DAYS.between(l.getDtLancamento(), novo.getDtLancamento()))));
        achado.ifPresent(l -> usados.add(l.getId()));
        return achado;
    }

    boolean pareceTransferencia(String descricao) {
        String texto = " " + CategorizadorExtrato.padrao(descricao) + " ";
        if (PALAVRAS.stream().anyMatch(p -> texto.contains(" " + p + " "))) return true;
        return !nome.isEmpty() && nome.stream().anyMatch(p -> texto.contains(" " + p + " "));
    }

    static boolean outraConta(FinanceiroLancamento a, FinanceiroLancamento b) {
        String x = CategorizadorExtrato.padrao(a.getNmConta());
        String y = CategorizadorExtrato.padrao(b.getNmConta());
        if (!x.isEmpty() && !y.isEmpty()) return !x.equals(y);
        return !Objects.equals(a.getIdImportacao(), b.getIdImportacao());
    }
}
