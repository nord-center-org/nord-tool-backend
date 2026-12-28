package br.com.nord_tool_backend.service.financeiro.recorrencia;

import br.com.nord_tool_backend.domain.FinanceiroLancamento;
import br.com.nord_tool_backend.domain.FinanceiroRecorrencia;
import br.com.nord_tool_backend.dto.FinanceiroRecorrenteSugeridoDto;
import br.com.nord_tool_backend.service.financeiro.importacao.CategorizadorExtrato;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Acha entradas e saídas que se repetem todo mês (SPEC-39 E07): mesma descrição (sem números), mesmo tipo, em pelo
 * menos 3 dos últimos 6 meses, com o valor de cada mês a até 10% da mediana. Não sugere o que já tem recorrência.
 */
public final class DetectorRecorrencia {

    static final int MESES_MINIMOS = 3;
    static final BigDecimal TOLERANCIA = new BigDecimal("0.10");

    private DetectorRecorrencia() {
    }

    public static List<FinanceiroRecorrenteSugeridoDto> sugestoes(List<FinanceiroLancamento> historico, List<FinanceiroRecorrencia> existentes) {
        Map<String, TreeMap<YearMonth, FinanceiroLancamento>> grupos = new LinkedHashMap<>();
        for (FinanceiroLancamento l : historico) {
            String padrao = CategorizadorExtrato.padrao(l.getDsLancamento());
            if (padrao.isEmpty() || l.getVlLancamento() == null || l.getDtLancamento() == null || Boolean.TRUE.equals(l.getInTransferencia())) continue;
            // um por mês: o primeiro do mês
            grupos.computeIfAbsent(l.getCdTipo() + "|" + padrao, k -> new TreeMap<>())
                    .merge(YearMonth.from(l.getDtLancamento()), l, (a, b) -> a.getDtLancamento().isAfter(b.getDtLancamento()) ? b : a);
        }
        List<FinanceiroRecorrenteSugeridoDto> lista = new ArrayList<>();
        for (Map.Entry<String, TreeMap<YearMonth, FinanceiroLancamento>> g : grupos.entrySet()) {
            List<FinanceiroLancamento> meses = new ArrayList<>(g.getValue().values());
            if (meses.size() < MESES_MINIMOS) continue;
            BigDecimal mediana = mediana(meses.stream().map(FinanceiroLancamento::getVlLancamento).toList());
            BigDecimal limite = mediana.multiply(TOLERANCIA);
            if (meses.stream().anyMatch(l -> l.getVlLancamento().subtract(mediana).abs().compareTo(limite) > 0)) continue;
            FinanceiroLancamento ultimo = meses.get(meses.size() - 1);
            String padrao = g.getKey().substring(g.getKey().indexOf('|') + 1);
            if (jaTemRecorrencia(existentes, ultimo.getCdTipo(), padrao, ultimo.getIdCategoria(), mediana)) continue;
            int dia = (int) Math.round(meses.stream().mapToInt(l -> l.getDtLancamento().getDayOfMonth()).sorted().skip(meses.size() / 2).findFirst().orElse(1));
            lista.add(new FinanceiroRecorrenteSugeridoDto(padrao, ultimo.getDsLancamento(), ultimo.getCdTipo(), ultimo.getIdCategoria(),
                    ultimo.getNmCategoria(), ultimo.getIdPessoa(), mediana.setScale(2, RoundingMode.HALF_UP), Math.min(dia, 28), meses.size()));
        }
        lista.sort(Comparator.comparing(FinanceiroRecorrenteSugeridoDto::getCdTipo)
                .thenComparing(FinanceiroRecorrenteSugeridoDto::getVlSugerido, Comparator.reverseOrder()));
        return lista;
    }

    private static boolean jaTemRecorrencia(List<FinanceiroRecorrencia> existentes, String tipo, String padrao, Long idCategoria, BigDecimal valor) {
        BigDecimal limite = valor.multiply(TOLERANCIA);
        return existentes.stream().filter(r -> !Boolean.FALSE.equals(r.getInAtivo()) && tipo.equals(r.getCdTipo())).anyMatch(r ->
                padrao.equals(CategorizadorExtrato.padrao(r.getDsRecorrencia()))
                        || (idCategoria != null && idCategoria.equals(r.getIdCategoria()) && r.getVlRecorrencia() != null
                        && r.getVlRecorrencia().subtract(valor).abs().compareTo(limite) <= 0));
    }

    static BigDecimal mediana(List<BigDecimal> valores) {
        List<BigDecimal> v = valores.stream().sorted().toList();
        int n = v.size();
        return n % 2 == 1 ? v.get(n / 2) : v.get(n / 2 - 1).add(v.get(n / 2)).divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
    }
}
