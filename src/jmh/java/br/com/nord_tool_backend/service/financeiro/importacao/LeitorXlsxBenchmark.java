package br.com.nord_tool_backend.service.financeiro.importacao;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * SPEC-08 E07: leitura de um extrato bancário em XLSX na importação do financeiro (SPEC-39). A planilha é montada
 * no setup com lançamentos sintéticos; o tempo medido é só o da leitura.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
public class LeitorXlsxBenchmark {

    /** Linhas do extrato: um mês comum e um ano inteiro. */
    @Param({"100", "2000"})
    public int linhas;

    private final LeitorXlsx leitor = new LeitorXlsx();
    private byte[] planilha;

    @Setup
    public void preparar() throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet("Extrato");
            CellStyle data = wb.createCellStyle();
            data.setDataFormat(wb.getCreationHelper().createDataFormat().getFormat("dd/mm/yyyy"));
            Row cabecalho = s.createRow(2);
            cabecalho.createCell(0).setCellValue("Data");
            cabecalho.createCell(1).setCellValue("Descrição");
            cabecalho.createCell(2).setCellValue("Valor");
            LocalDate dia = LocalDate.of(2026, 1, 1);
            for (int i = 0; i < linhas; i++) {
                Row r = s.createRow(3 + i);
                r.createCell(0).setCellValue(dia.plusDays(i % 365));
                r.getCell(0).setCellStyle(data);
                r.createCell(1).setCellValue("Compra Loja Ficticia " + (i % 50));
                r.createCell(2).setCellValue(i % 7 == 0 ? 1500.0 : -(10 + i % 90) - 0.9);
            }
            wb.write(out);
            planilha = out.toByteArray();
        }
        // A leitura ignora linhas que não reconhece: confere fora da medição que todas as linhas foram lidas.
        int lidas = leitor.ler(planilha).size();
        if (lidas != linhas) throw new IllegalStateException("A planilha sintética rendeu " + lidas + " movimentos, esperava " + linhas);
    }

    @Benchmark
    public List<MovimentoExtrato> ler() {
        return leitor.ler(planilha);
    }
}
