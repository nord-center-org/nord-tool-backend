package br.com.nord_tool_backend.service.projecao;

import br.com.nord_tool_backend.domain.FinanceiroCategoria;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * SPEC-08 E07: custo da projeção do mês na Gestão financeira, que roda a cada abertura da tela Mês.
 * 40 categorias, 12 meses de histórico e duas faturas abertas; os valores são sintéticos.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
public class ProjecaoCalculatorBenchmark {

    private static final String[] PROJECOES = {"FIXA_MEDIA", "FIXA_VALOR", "RITMO_FATURA", "VARIAVEL_MEDIA", "MANUAL"};

    private ProjecaoCalculator.Entrada mesEmAndamento;
    private ProjecaoCalculator.Entrada mesFechado;

    @Setup
    public void preparar() {
        YearMonth mes = YearMonth.of(2026, 12);
        List<FinanceiroCategoria> categorias = new ArrayList<>();
        Map<Long, BigDecimal> real = new HashMap<>();
        Map<Long, Integer> quantidade = new HashMap<>();
        Map<Long, BigDecimal> recorrencias = new HashMap<>();
        Map<YearMonth, Map<Long, BigDecimal>> historico = new HashMap<>();
        for (long id = 1; id <= 40; id++) {
            FinanceiroCategoria c = new FinanceiroCategoria();
            c.setId(id);
            c.setNmCategoria("Categoria " + id);
            c.setCdTipo(id <= 8 ? "ENTRADA" : "SAIDA");
            c.setCdProjecao(PROJECOES[(int) (id % PROJECOES.length)]);
            c.setNrOrdem((int) id);
            c.setInAtivo(true);
            categorias.add(c);
            if (id % 2 == 0) {
                real.put(id, BigDecimal.valueOf(100 + id * 7));
                quantidade.put(id, (int) (id % 4) + 1);
            }
            if (id % 5 == 1) recorrencias.put(id, BigDecimal.valueOf(250));
        }
        for (int m = 1; m <= 12; m++) {
            Map<Long, BigDecimal> doMes = new HashMap<>();
            for (long id = 1; id <= 40; id++) doMes.put(id, BigDecimal.valueOf(80 + (id * m) % 300));
            historico.put(mes.minusMonths(m), doMes);
        }
        List<ProjecaoCalculator.Fatura> faturas = List.of(
                new ProjecaoCalculator.Fatura(2L, BigDecimal.valueOf(800), LocalDate.of(2026, 12, 10)),
                new ProjecaoCalculator.Fatura(12L, BigDecimal.valueOf(450), LocalDate.of(2026, 12, 12)));
        mesEmAndamento = new ProjecaoCalculator.Entrada(mes, true, categorias, real, quantidade, historico, recorrencias, faturas, 3, 8);
        mesFechado = new ProjecaoCalculator.Entrada(mes, false, categorias, real, quantidade, historico, recorrencias, faturas, 3, 8);
    }

    @Benchmark
    public ProjecaoCalculator.Resultado mesEmAndamentoComEstimativa() {
        return ProjecaoCalculator.calcular(mesEmAndamento);
    }

    @Benchmark
    public ProjecaoCalculator.Resultado mesFechadoSemEstimativa() {
        return ProjecaoCalculator.calcular(mesFechado);
    }
}
