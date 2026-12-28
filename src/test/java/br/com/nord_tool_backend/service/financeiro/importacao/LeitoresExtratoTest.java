package br.com.nord_tool_backend.service.financeiro.importacao;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Extratos fictícios montados no próprio teste: nenhum banco, nome ou valor real. */
class LeitoresExtratoTest {

    private static final String OFX_SGML = """
            OFXHEADER:100
            DATA:OFXSGML
            CHARSET:1252

            <OFX><BANKMSGSRSV1><STMTTRNRS><STMTRS><BANKTRANLIST>
            <STMTTRN><TRNTYPE>CREDIT<DTPOSTED>20261103120000[-3:BRT]<TRNAMT>1500.00<FITID>A1<MEMO>PIX RECEBIDO PESSOA TESTE
            <STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20261104<TRNAMT>-87,40<FITID>A2<NAME>MERCADO EXEMPLO
            </BANKTRANLIST></STMTRS></STMTTRNRS></BANKMSGSRSV1></OFX>
            """;

    @Test
    void ofxSgmlLeDataValorEDescricao() {
        LeitorOfx l = new LeitorOfx();
        byte[] b = OFX_SGML.getBytes(Charset.forName("windows-1252"));
        assertTrue(l.reconhece("extrato.ofx", b));
        List<MovimentoExtrato> m = l.ler(b);
        assertEquals(2, m.size());
        assertEquals(LocalDate.of(2026, 11, 3), m.get(0).data());
        assertEquals(new BigDecimal("1500.00"), m.get(0).valor());
        assertEquals("PIX RECEBIDO PESSOA TESTE", m.get(0).descricao());
        assertEquals(new BigDecimal("-87.40"), m.get(1).valor());
        assertEquals("MERCADO EXEMPLO", m.get(1).descricao());
    }

    @Test
    void ofxXmlComTagsFechadas() {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><OFX><STMTTRN><DTPOSTED>20261201</DTPOSTED><TRNAMT>-12.5</TRNAMT>"
                + "<MEMO>Padaria Ficticia &amp; Cia</MEMO></STMTTRN></OFX>";
        List<MovimentoExtrato> m = new LeitorOfx().ler(xml.getBytes(StandardCharsets.UTF_8));
        assertEquals(1, m.size());
        assertEquals("Padaria Ficticia & Cia", m.get(0).descricao());
    }

    @Test
    void csvComPontoEVirgulaValorBrasileiroESaldoIgnorado() {
        String csv = """
                Extrato conta corrente
                Data;Lançamento;Valor (R$);Saldo (R$)
                01/11/2026;Saldo anterior;;1.000,00
                03/11/2026;"Pix recebido; Pessoa Teste";1.500,00;2.500,00
                04/11/2026;Mercado Exemplo;-87,40;2.412,60
                """;
        byte[] b = csv.getBytes(Charset.forName("windows-1252"));
        LeitorCsv l = new LeitorCsv();
        assertTrue(l.reconhece("extrato.csv", b));
        List<MovimentoExtrato> m = l.ler(b);
        assertEquals(2, m.size());
        assertEquals("Pix recebido; Pessoa Teste", m.get(0).descricao());
        assertEquals(new BigDecimal("1500.00"), m.get(0).valor());
        assertEquals(new BigDecimal("-87.40"), m.get(1).valor());
    }

    @Test
    void csvEmInglesComDataIso() {
        String csv = "date,description,credito,debito\n2026-11-05,Salario Empresa Ficticia,5000.00,\n2026-11-06,Aluguel Teste,,1200.00\n";
        List<MovimentoExtrato> m = new LeitorCsv().ler(csv.getBytes(StandardCharsets.UTF_8));
        assertEquals(2, m.size());
        assertEquals(LocalDate.of(2026, 11, 5), m.get(0).data());
        assertEquals(new BigDecimal("-1200.00"), m.get(1).valor());
    }

    @Test
    void csvComCreditoEDebito() {
        String csv = "Data,Histórico,Crédito,Débito\n05/11/2026,Salario Empresa Ficticia,\"5.000,00\",\n06/11/2026,Aluguel Teste,,\"1.200,00\"\n";
        List<MovimentoExtrato> m = new LeitorCsv().ler(csv.getBytes(StandardCharsets.UTF_8));
        assertEquals(2, m.size());
        assertEquals(new BigDecimal("5000.00"), m.get(0).valor());
        assertEquals(new BigDecimal("-1200.00"), m.get(1).valor());
    }

    @Test
    void xlsxComDataEValorNumericos() throws Exception {
        byte[] b;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet("Extrato");
            CellStyle data = wb.createCellStyle();
            data.setDataFormat(wb.getCreationHelper().createDataFormat().getFormat("dd/mm/yyyy"));
            Row h = s.createRow(2);
            h.createCell(0).setCellValue("Data");
            h.createCell(1).setCellValue("Descrição");
            h.createCell(2).setCellValue("Valor");
            Row r = s.createRow(3);
            r.createCell(0).setCellValue(LocalDate.of(2026, 11, 7));
            r.getCell(0).setCellStyle(data);
            r.createCell(1).setCellValue("Assinatura Exemplo");
            r.createCell(2).setCellValue(-39.9);
            wb.write(out);
            b = out.toByteArray();
        }
        LeitorXlsx l = new LeitorXlsx();
        assertTrue(l.reconhece("x.xlsx", b));
        assertFalse(new LeitorCsv().reconhece("x.xlsx", b));
        List<MovimentoExtrato> m = l.ler(b);
        assertEquals(1, m.size());
        assertEquals(LocalDate.of(2026, 11, 7), m.get(0).data());
        assertEquals(0, new BigDecimal("-39.9").compareTo(m.get(0).valor()));
    }

    @Test
    void tabelaSemColunaDeDataERecusada() {
        assertThrows(ExtratoIlegivelException.class, () -> LeituraTabela.ler(List.of(List.of("a", "b"), List.of("1", "2"))));
    }

    @Test
    void numerosEmVariosFormatos() {
        assertEquals(new BigDecimal("1234.56"), LeituraTabela.numero("R$ 1.234,56").orElseThrow());
        assertEquals(new BigDecimal("-12.00"), LeituraTabela.numero("(12,00)").orElseThrow());
        assertEquals(new BigDecimal("-150.00"), LeituraTabela.numero("150,00 D").orElseThrow());
        assertEquals(new BigDecimal("-1234.56"), LeituraTabela.numero("-1,234.56").orElseThrow());
        assertTrue(LeituraTabela.numero("abc").isEmpty());
    }
}
