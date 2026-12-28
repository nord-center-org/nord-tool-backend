package br.com.nord_tool_backend.service.financeiro.importacao;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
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
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * SPEC-08 E07: leitura de um extrato bancário em PDF na importação do financeiro (SPEC-39). O backend não monta
 * PDF hoje (a montagem fica no frontend), então o PDF do lado do servidor que vale medir é a leitura. O arquivo é
 * montado no setup, com 45 lançamentos sintéticos por página.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
public class LeitorPdfBenchmark {

    private static final int POR_PAGINA = 45;

    /** Páginas do extrato: um mês comum e um extrato longo. */
    @Param({"2", "20"})
    public int paginas;

    private final LeitorPdf leitor = new LeitorPdf();
    private byte[] pdf;

    @Setup
    public void preparar() throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDType1Font fonte = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            double saldo = 1000;
            int n = 0;
            for (int p = 0; p < paginas; p++) {
                PDPage pagina = new PDPage();
                doc.addPage(pagina);
                try (PDPageContentStream cs = new PDPageContentStream(doc, pagina)) {
                    cs.beginText();
                    cs.setFont(fonte, 10);
                    cs.newLineAtOffset(40, 740);
                    if (p == 0) {
                        for (String l : List.of("Banco Ficticio S.A.  Extrato de conta corrente", "Periodo: 01/11/2026 a 30/11/2026",
                                "Data   Lancamento   Valor   Saldo", "01/11  SALDO ANTERIOR  1.000,00")) {
                            cs.showText(l);
                            cs.newLineAtOffset(0, -14);
                        }
                    }
                    for (int i = 0; i < POR_PAGINA; i++, n++) {
                        double valor = n % 9 == 0 ? 1500 : -(12 + n % 80) - 0.4;
                        saldo += valor;
                        cs.showText(String.format(Locale.ROOT, "%02d/11  MERCADO EXEMPLO %d  %s  %s", 1 + n % 28, n % 40, real(valor), real(saldo)));
                        cs.newLineAtOffset(0, -14);
                    }
                    cs.endText();
                }
            }
            doc.save(out);
            pdf = out.toByteArray();
        }
        // A leitura ignora linhas que não reconhece: confere fora da medição que todos os lançamentos foram lidos.
        int lidos = leitor.ler(pdf).size();
        if (lidos != paginas * POR_PAGINA) {
            throw new IllegalStateException("O PDF sintético rendeu " + lidos + " movimentos, esperava " + paginas * POR_PAGINA);
        }
    }

    private static String real(double v) {
        return String.format(Locale.forLanguageTag("pt-BR"), "%,.2f", v);
    }

    @Benchmark
    public List<MovimentoExtrato> ler() {
        return leitor.ler(pdf);
    }
}
