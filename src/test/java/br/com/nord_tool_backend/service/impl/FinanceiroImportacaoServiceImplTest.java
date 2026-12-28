package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.FinanceiroCategoria;
import br.com.nord_tool_backend.domain.FinanceiroImportacao;
import br.com.nord_tool_backend.domain.FinanceiroLancamento;
import br.com.nord_tool_backend.domain.FinanceiroMes;
import br.com.nord_tool_backend.domain.FinanceiroPessoa;
import br.com.nord_tool_backend.dto.FinanceiroAchadoDto;
import br.com.nord_tool_backend.dto.FinanceiroImportacaoDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.repository.FinanceiroImportacaoRepository;
import br.com.nord_tool_backend.repository.FinanceiroProjecaoRepository;
import br.com.nord_tool_backend.repository.FinanceiroRegraCategoriaRepository;
import br.com.nord_tool_backend.repository.FinanceiroRepository;
import br.com.nord_tool_backend.security.EscopoDono;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.financeiro.importacao.LeitorExtrato;
import br.com.nord_tool_backend.service.financeiro.importacao.LeitorPdf;
import br.com.nord_tool_backend.service.financeiro.importacao.LeituraTextoExtrato;
import br.com.nord_tool_backend.service.financeiro.importacao.MovimentoExtrato;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import br.com.nord_tool_backend.domain.FinanceiroRegraCategoria;
import br.com.nord_tool_backend.service.financeiro.importacao.CategorizadorExtrato;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.assertFalse;
import br.com.nord_tool_backend.service.financeiro.importacao.ExtratoIlegivelException;
import br.com.nord_tool_backend.service.financeiro.importacao.LeitorCsv;
import br.com.nord_tool_backend.service.financeiro.importacao.LeitorOfx;
import br.com.nord_tool_backend.service.financeiro.importacao.LeitorXlsx;
import br.com.nord_tool_backend.service.financeiro.importacao.ConciliadorExtrato;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import static org.mockito.Mockito.doAnswer;
import br.com.nord_tool_backend.service.financeiro.importacao.LeituraTabela;

/** Dados fictícios: nenhum extrato real. */
class FinanceiroImportacaoServiceImplTest {

    private FinanceiroImportacaoRepository importacoes;
    private FinanceiroRepository financeiro;
    private FinanceiroProjecaoRepository projecao;
    private FinanceiroRegraCategoriaRepository regras;
    private EscopoDono escopo;
    private final List<MovimentoExtrato> lidos = new ArrayList<>();
    private final Set<String> gravados = new HashSet<>();
    private FinanceiroImportacaoServiceImpl service;

    private final LeitorExtrato leitor = new LeitorExtrato() {
        @Override public String formato() { return "TESTE"; }
        @Override public boolean reconhece(String nome, byte[] conteudo) { return nome.endsWith(".teste"); }
        @Override public List<MovimentoExtrato> ler(byte[] conteudo) { return lidos; }
    };

    @BeforeEach
    void setUp() {
        importacoes = mock(FinanceiroImportacaoRepository.class);
        financeiro = mock(FinanceiroRepository.class);
        projecao = mock(FinanceiroProjecaoRepository.class);
        escopo = mock(EscopoDono.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<LeitorExtrato> provedor = mock(ObjectProvider.class);
        when(provedor.orderedStream()).thenAnswer(i -> Stream.of(leitor));
        regras = mock(FinanceiroRegraCategoriaRepository.class);
        service = new FinanceiroImportacaoServiceImpl(importacoes, financeiro, projecao, regras, provedor, escopo, mock(AutorizacaoService.class));
        FinanceiroPessoa eu = new FinanceiroPessoa();
        eu.setId(3L);
        eu.setInAtivo(true);
        when(financeiro.listarPessoas()).thenReturn(List.of(eu));
        when(financeiro.listarCategorias()).thenReturn(List.of());
        when(financeiro.inserirCategoria(any())).thenAnswer(i -> "ENTRADA".equals(((FinanceiroCategoria) i.getArgument(0)).getCdTipo()) ? 20L : 21L);
        when(importacoes.inserir(any())).thenReturn(9L);
        when(importacoes.buscar(9L)).thenReturn(Optional.empty());
        when(projecao.buscarMes(any())).thenReturn(Optional.empty());
        when(financeiro.buscarLancamentoPorRequisicao(anyString())).thenAnswer(i -> gravados.contains((String) i.getArgument(0)) ? Optional.of(1L) : Optional.empty());
        when(financeiro.inserirLancamento(any())).thenAnswer(i -> {
            FinanceiroLancamento l = i.getArgument(0);
            return gravados.add(l.getCdRequisicao()) ? Optional.of(100L + gravados.size()) : Optional.empty();
        });
    }

    private static MovimentoExtrato mov(String data, String descricao, String valor) {
        return new MovimentoExtrato(LocalDate.parse(data), descricao, new BigDecimal(valor));
    }

    @Test
    void lancaCadaMovimentacaoRealizadaComOSinalVirandoTipo() {
        lidos.addAll(List.of(mov("2026-11-03", "PIX RECEBIDO FULANO TESTE", "1500.00"), mov("2026-11-04", "COMERCIO EXEMPLO", "-87.40")));
        FinanceiroImportacaoDto r = service.importar("extrato.teste", new byte[]{1}, null, 7L);

        ArgumentCaptor<FinanceiroLancamento> c = ArgumentCaptor.forClass(FinanceiroLancamento.class);
        verify(financeiro, times(2)).inserirLancamento(c.capture());
        FinanceiroLancamento entrada = c.getAllValues().get(0);
        FinanceiroLancamento saida = c.getAllValues().get(1);
        assertEquals(20L, entrada.getIdCategoria());
        assertEquals(21L, saida.getIdCategoria());
        assertEquals(new BigDecimal("87.40"), saida.getVlLancamento());
        assertEquals(LocalDate.parse("2026-11-01"), saida.getDtCompetencia());
        assertTrue(saida.getInRealizado());
        assertEquals(9L, saida.getIdImportacao());
        assertEquals(3L, saida.getIdPessoa());
        assertEquals(2, r.getQtLancadas());
        assertEquals(2, r.getQtAClassificar());
        assertEquals(LocalDate.parse("2026-11-03"), r.getDtInicio());
    }

    @Test
    void oMesmoExtratoDeNovoNaoDuplicaMasDoisGastosIguaisNoMesmoDiaEntram() {
        lidos.addAll(List.of(mov("2026-11-05", "CAFE EXEMPLO", "-6.50"), mov("2026-11-05", "CAFE EXEMPLO", "-6.50")));
        FinanceiroImportacaoDto primeira = service.importar("a.teste", new byte[]{1}, null, 7L);
        FinanceiroImportacaoDto segunda = service.importar("a.teste", new byte[]{1}, null, 7L);
        assertEquals(2, primeira.getQtLancadas());
        assertEquals(0, segunda.getQtLancadas());
        assertEquals(2, segunda.getQtRepetidas());
    }

    @Test
    void mesFechadoFicaDeFora() {
        FinanceiroMes mes = new FinanceiroMes();
        mes.setInFechado(true);
        when(projecao.buscarMes(LocalDate.parse("2026-10-01"))).thenReturn(Optional.of(mes));
        lidos.addAll(List.of(mov("2026-10-30", "CONTA EXEMPLO", "-50"), mov("2026-11-02", "CONTA EXEMPLO", "-50")));
        FinanceiroImportacaoDto r = service.importar("a.teste", new byte[]{1}, null, 7L);
        assertEquals(1, r.getQtLancadas());
        assertEquals(1, r.getQtMesFechado());
    }

    @Test
    void formatoDesconhecidoEArquivoVazioSaoRecusados() {
        assertThrows(EntradaInvalidaException.class, () -> service.importar("x.pdf", new byte[]{1}, null, 7L));
        assertThrows(EntradaInvalidaException.class, () -> service.importar("x.teste", new byte[0], null, 7L));
        verify(importacoes, never()).inserir(any());
    }

    @Test
    void aChaveMudaComODonoEIgnoraAcentoECaixa() {
        MovimentoExtrato m = mov("2026-11-05", "Padaria São João", "-10.00");
        assertEquals(FinanceiroImportacaoServiceImpl.chave(1L, m), FinanceiroImportacaoServiceImpl.chave(1L, mov("2026-11-05", "PADARIA SAO JOAO", "-10")));
        assertNotEquals(FinanceiroImportacaoServiceImpl.chave(1L, m), FinanceiroImportacaoServiceImpl.chave(2L, m));
    }

    @Test
    void desfazerRecusaQuandoSobraLancamentoEmMesFechado() {
        FinanceiroImportacao imp = new FinanceiroImportacao();
        imp.setId(9L);
        imp.setCdSituacao("CONCLUIDA");
        when(importacoes.buscar(9L)).thenReturn(Optional.of(imp));
        when(importacoes.contarLancamentos(9L)).thenReturn(2);
        assertThrows(EntradaInvalidaException.class, () -> service.desfazer(9L));
        verify(importacoes, never()).marcarDesfeita(any());

        when(importacoes.contarLancamentos(9L)).thenReturn(0);
        service.desfazer(9L);
        verify(importacoes).marcarDesfeita(9L);
    }

    @Test
    void aprenderGravaARegraEMoveSoOsImportadosComAMesmaDescricao() {
        FinanceiroCategoria aClassificar = new FinanceiroCategoria();
        aClassificar.setId(21L);
        aClassificar.setNmCategoria("A classificar");
        aClassificar.setCdTipo("SAIDA");
        FinanceiroCategoria lazer = new FinanceiroCategoria();
        lazer.setId(5L);
        lazer.setNmCategoria("Lazer");
        lazer.setCdTipo("SAIDA");
        when(financeiro.listarCategorias()).thenReturn(List.of(aClassificar, lazer));
        FinanceiroLancamento igual = new FinanceiroLancamento();
        igual.setId(1L);
        igual.setCdTipo("SAIDA");
        igual.setDsLancamento("PIX ENVIADO 03/12 CLUBE TESTE");
        FinanceiroLancamento outro = new FinanceiroLancamento();
        outro.setId(2L);
        outro.setCdTipo("SAIDA");
        outro.setDsLancamento("PIX ENVIADO 03/12 OUTRA PESSOA");
        when(regras.pendentes(List.of(21L))).thenReturn(List.of(igual, outro));
        when(regras.reclassificar(List.of(1L), List.of(21L), 5L)).thenReturn(1);

        br.com.nord_tool_backend.form.FinanceiroRegraCategoriaForm form = new br.com.nord_tool_backend.form.FinanceiroRegraCategoriaForm();
        form.setDsPadrao("pix enviado clube teste");
        form.setCdTipo("SAIDA");
        form.setIdCategoria(5L);
        assertEquals(1, service.aprenderCategoria(form, 7L));
        verify(regras).gravar(any(), org.mockito.ArgumentMatchers.eq(7L));

        form.setIdCategoria(21L);
        assertThrows(EntradaInvalidaException.class, () -> service.aprenderCategoria(form, 7L));
    }

    // ---------- CategorizadorExtrato (pela política de testes, fica no teste do ServiceImpl) ----------


    private static FinanceiroCategoria cat(long id, String nome, String tipo) {
        FinanceiroCategoria c = new FinanceiroCategoria();
        c.setId(id);
        c.setNmCategoria(nome);
        c.setCdTipo(tipo);
        c.setInAtivo(true);
        return c;
    }

    private static final List<FinanceiroCategoria> CATEGORIAS = List.of(cat(1, "Salário", "ENTRADA"), cat(2, "Moradia", "SAIDA"),
            cat(3, "Assinaturas", "SAIDA"), cat(4, "Contas da casa", "SAIDA"), cat(5, "Lazer", "SAIDA"));

    private static MovimentoExtrato m(String d, String v) {
        return new MovimentoExtrato(LocalDate.of(2026, 11, 5), d, new BigDecimal(v));
    }

    @Test
    void palavrasComunsVaoParaAsCategoriasQueAPessoaTem() {
        assertEquals(Optional.of(1L), CategorizadorExtrato.categoria(m("CRED SALARIO EMPRESA FICTICIA", "5000"), CATEGORIAS, List.of()));
        assertEquals(Optional.of(3L), CategorizadorExtrato.categoria(m("NETFLIX.COM 11/2026", "-39.90"), CATEGORIAS, List.of()));
        assertEquals(Optional.of(4L), CategorizadorExtrato.categoria(m("DEB AUT ENERGIA ELETRICA", "-180"), CATEGORIAS, List.of()));
        // sem categoria "Mercado" cadastrada: fica para classificar
        assertEquals(Optional.empty(), CategorizadorExtrato.categoria(m("SUPERMERCADO EXEMPLO", "-80"), CATEGORIAS, List.of()));
        // tipo diferente não casa: entrada com "aluguel" não vira Moradia
        assertEquals(Optional.empty(), CategorizadorExtrato.categoria(m("ALUGUEL RECEBIDO", "1200"), CATEGORIAS, List.of()));
    }

    @Test
    void regraDaPessoaVemAntesDaPalavraComumEAMaisLongaGanha() {
        FinanceiroRegraCategoria geral = new FinanceiroRegraCategoria();
        geral.setDsPadrao("pix enviado");
        geral.setCdTipo("SAIDA");
        geral.setIdCategoria(4L);
        FinanceiroRegraCategoria especifica = new FinanceiroRegraCategoria();
        especifica.setDsPadrao("pix enviado clube teste");
        especifica.setCdTipo("SAIDA");
        especifica.setIdCategoria(5L);
        List<FinanceiroRegraCategoria> regras = List.of(especifica, geral);
        assertEquals(Optional.of(5L), CategorizadorExtrato.categoria(m("PIX ENVIADO 03/12 CLUBE TESTE", "-50"), CATEGORIAS, regras));
        assertEquals(Optional.of(4L), CategorizadorExtrato.categoria(m("PIX ENVIADO 04/12 OUTRA PESSOA", "-50"), CATEGORIAS, regras));
    }

    @Test
    void padraoTiraNumerosAcentoEPontuacao() {
        assertEquals("pix enviado joao", CategorizadorExtrato.padrao("PIX ENVIADO 27/11 JOÃO - 123"));
        assertEquals("", CategorizadorExtrato.padrao("12/11 123"));
    }

    // ---------- LeitoresExtrato (pela política de testes, fica no teste do ServiceImpl) ----------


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

    // ---------- LeitorPdf e LeituraTextoExtrato (E04) ----------

    private static byte[] pdf(String... linhas) throws Exception {
        try (org.apache.pdfbox.pdmodel.PDDocument doc = new org.apache.pdfbox.pdmodel.PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            org.apache.pdfbox.pdmodel.PDPage page = new org.apache.pdfbox.pdmodel.PDPage();
            doc.addPage(page);
            if (linhas.length > 0) {
                try (org.apache.pdfbox.pdmodel.PDPageContentStream cs = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, page)) {
                    cs.beginText();
                    cs.setFont(new org.apache.pdfbox.pdmodel.font.PDType1Font(org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA), 10);
                    cs.newLineAtOffset(40, 740);
                    for (String l : linhas) {
                        cs.showText(l);
                        cs.newLineAtOffset(0, -14);
                    }
                    cs.endText();
                }
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    @Test
    void pdfComValorESaldoNaMesmaLinha() throws Exception {
        byte[] b = pdf("Banco Ficticio S.A.  Extrato de conta corrente",
                "Periodo: 01/11/2026 a 30/11/2026",
                "Data   Lancamento   Valor   Saldo",
                "01/11  SALDO ANTERIOR  1.000,00",
                "03/11  PIX RECEBIDO PESSOA TESTE  1.500,00  2.500,00",
                "04/11  MERCADO EXEMPLO  -87,40  2.412,60",
                "05/11  TARIFA PACOTE TESTE  25,00 D  2.387,60",
                "06/11  ESTORNO LOJA FICTICIA  10,00 C  2.397,60",
                "Total de lancamentos  1.397,60");
        LeitorPdf l = new LeitorPdf();
        assertTrue(l.reconhece("qualquer.pdf", b));
        assertFalse(new LeitorCsv().reconhece("sem-extensao", b));
        List<MovimentoExtrato> m = l.ler(b);
        assertEquals(4, m.size());
        assertEquals(LocalDate.of(2026, 11, 3), m.get(0).data());
        assertEquals("PIX RECEBIDO PESSOA TESTE", m.get(0).descricao());
        assertEquals(new BigDecimal("1500.00"), m.get(0).valor());
        assertEquals(new BigDecimal("-87.40"), m.get(1).valor());
        assertEquals(new BigDecimal("-25.00"), m.get(2).valor());
        assertEquals(new BigDecimal("10.00"), m.get(3).valor());
    }

    @Test
    void pdfSemTextoESemSinalDeSaidaSaoRecusados() throws Exception {
        LeitorPdf l = new LeitorPdf();
        assertThrows(ExtratoIlegivelException.class, () -> l.ler(pdf()));
        assertThrows(ExtratoIlegivelException.class, () -> l.ler(pdf("Periodo 01/11/2026 a 30/11/2026", "03/11  COMPRA EXEMPLO  50,00")));
        assertThrows(ExtratoIlegivelException.class, () -> l.ler("%PDF-1.7 corrompido".getBytes(StandardCharsets.US_ASCII)));
        assertFalse(l.reconhece("extrato.pdf", "Data;Valor".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void textoDeExtratoViraOAnoQuandoODiaNaoTemAno() {
        List<MovimentoExtrato> m = LeituraTextoExtrato.ler("""
                Extrato de 20/12/2026 a 10/01/2027
                28/12 LOJA TESTE -30,00
                05/01 SALARIO EMPRESA FICTICIA R$ 4.000,00
                07/01/2027 CONTA DE LUZ EXEMPLO -120,15
                linha sem valor 08/01
                """);
        assertEquals(3, m.size());
        assertEquals(LocalDate.of(2026, 12, 28), m.get(0).data());
        assertEquals(LocalDate.of(2027, 1, 5), m.get(1).data());
        assertEquals(new BigDecimal("4000.00"), m.get(1).valor());
        assertEquals(LocalDate.of(2027, 1, 7), m.get(2).data());
    }

    // ---------- SPEC-39 E13: conferência como contador, com dois bancos fictícios ----------

    /** Um "banco de dados" em memória: o que o extrato lança passa a valer para a próxima conferência. */
    private final List<FinanceiroLancamento> base = new ArrayList<>();
    private long proximaImportacao = 40L;

    private void usarBaseEmMemoria() {
        doAnswer(i -> ++proximaImportacao).when(importacoes).inserir(any());
        when(importacoes.candidatos(any(), any())).thenAnswer(i -> {
            LocalDate de = i.getArgument(0);
            LocalDate ate = i.getArgument(1);
            return base.stream().filter(l -> !l.getDtLancamento().isBefore(de) && !l.getDtLancamento().isAfter(ate)).toList();
        });
        doAnswer(i -> {
            FinanceiroLancamento l = i.getArgument(0);
            if (!gravados.add(l.getCdRequisicao())) return Optional.empty();
            FinanceiroLancamento salvo = copia(l, 500L + base.size());
            salvo.setCdTipo(l.getIdCategoria() == 20L ? "ENTRADA" : "SAIDA");
            base.add(salvo);
            return Optional.of(salvo.getId());
        }).when(financeiro).inserirLancamento(any());
        doAnswer(i -> {
            base.stream().filter(l -> l.getId().equals(i.getArgument(0))).forEach(l -> l.setInRealizado(true));
            return null;
        }).when(importacoes).confirmar(any());
    }

    private static FinanceiroLancamento copia(FinanceiroLancamento l, Long id) {
        FinanceiroLancamento c = new FinanceiroLancamento();
        c.setId(id);
        c.setDtLancamento(l.getDtLancamento());
        c.setDsLancamento(l.getDsLancamento());
        c.setVlLancamento(l.getVlLancamento());
        c.setIdImportacao(l.getIdImportacao());
        c.setNmConta(l.getNmConta());
        c.setInRealizado(l.getInRealizado());
        c.setInRevisar(l.getInRevisar());
        c.setIdCategoria(l.getIdCategoria());
        return c;
    }

    private FinanceiroLancamento manual(long id, String data, String descricao, String valor, String tipo, boolean pago) {
        FinanceiroLancamento l = new FinanceiroLancamento();
        l.setId(id);
        l.setDtLancamento(LocalDate.parse(data));
        l.setDsLancamento(descricao);
        l.setVlLancamento(new BigDecimal(valor));
        l.setCdTipo(tipo);
        l.setInRealizado(pago);
        base.add(l);
        return l;
    }

    private FinanceiroImportacaoDto anexar(String conta, MovimentoExtrato... movimentos) {
        lidos.clear();
        lidos.addAll(List.of(movimentos));
        return service.importar("extrato.teste", new byte[]{1}, null, conta, 7L);
    }

    @Test
    void lancamentoManualIgualNaoDuplicaEPassaAPago() {
        usarBaseEmMemoria();
        FinanceiroLancamento mercado = manual(1L, "2026-11-02", "Mercado da semana", "87.40", "SAIDA", false);
        FinanceiroImportacaoDto r = anexar("Banco Alfa", mov("2026-11-04", "COMPRA CARTAO MERCADO EXEMPLO", "-87.40"));
        assertEquals(0, r.getQtLancadas());
        assertEquals(1, r.getQtJaLancadas());
        assertTrue(mercado.getInRealizado());
        assertEquals("JA_LANCADA", r.getAchados().get(0).getCdAchado());
        assertEquals(1L, r.getAchados().get(0).getIdLancamento());
    }

    @Test
    void duasComprasIguaisNoExtratoComUmaLancadaAMaoEntraSoAOutra() {
        usarBaseEmMemoria();
        manual(1L, "2026-11-05", "Café", "6.50", "SAIDA", true);
        FinanceiroImportacaoDto r = anexar("Banco Alfa", mov("2026-11-05", "CAFE EXEMPLO", "-6.50"), mov("2026-11-05", "CAFE EXEMPLO", "-6.50"));
        assertEquals(1, r.getQtJaLancadas());
        assertEquals(1, r.getQtLancadas());
        assertEquals(0, r.getQtRevisar());
    }

    @Test
    void duasComprasIguaisLegitimasEntramAsDuasSemRevisar() {
        usarBaseEmMemoria();
        FinanceiroImportacaoDto r = anexar("Banco Alfa", mov("2026-11-06", "LANCHONETE EXEMPLO", "-18.00"), mov("2026-11-06", "LANCHONETE EXEMPLO", "-18.00"));
        assertEquals(2, r.getQtLancadas());
        assertEquals(0, r.getQtRevisar());
    }

    @Test
    void extratoDaMesmaContaQueSeSobrepoeComOutraDescricaoNaoRepete() {
        usarBaseEmMemoria();
        anexar("Banco Alfa", mov("2026-11-10", "PADARIA EXEMPLO", "-12.00"), mov("2026-11-11", "POSTO EXEMPLO", "-150.00"));
        FinanceiroImportacaoDto r = anexar(" banco  alfa ", mov("2026-11-10", "COMPRA PADARIA EXEMPLO CENTRO 1234", "-12.00"), mov("2026-11-20", "LIVRARIA EXEMPLO", "-40.00"));
        assertEquals(1, r.getQtRepetidas());
        assertEquals(1, r.getQtLancadas());
    }

    @Test
    void parecidaDeOutroBancoEntraMarcadaParaRevisar() {
        usarBaseEmMemoria();
        anexar("Banco Alfa", mov("2026-11-12", "LOJA EXEMPLO", "-50.00"));
        FinanceiroImportacaoDto r = anexar("Banco Beta", mov("2026-11-13", "COMERCIO TESTE", "-50.00"));
        assertEquals(1, r.getQtLancadas());
        assertEquals(1, r.getQtRevisar());
        FinanceiroLancamento novo = base.get(base.size() - 1);
        assertTrue(novo.getInRevisar());
        assertEquals("Banco Beta", novo.getNmConta());
        assertEquals("REVISAR", r.getAchados().get(0).getCdAchado());
        assertTrue(r.getAchados().get(0).getDsMotivo().contains("12/11/2026"));
    }

    @Test
    void oMesmoGastoEmDoisBancosNaoSomeComoRepetido() {
        usarBaseEmMemoria();
        anexar("Banco Alfa", mov("2026-11-01", "TARIFA PACOTE SERVICOS", "-30.00"));
        FinanceiroImportacaoDto r = anexar("Banco Beta", mov("2026-11-01", "TARIFA PACOTE SERVICOS", "-30.00"));
        assertEquals(1, r.getQtLancadas());
        assertEquals(0, r.getQtRepetidas());
        assertEquals(1, r.getQtRevisar());
    }

    @Test
    void manualForaDaJanelaDeDiasNaoCasa() {
        usarBaseEmMemoria();
        manual(1L, "2026-11-01", "Mercado", "87.40", "SAIDA", false);
        FinanceiroImportacaoDto r = anexar("Banco Alfa", mov("2026-11-09", "MERCADO EXEMPLO", "-87.40"));
        assertEquals(1, r.getQtLancadas());
        assertEquals(0, r.getQtJaLancadas());
    }

    @Test
    void entradaNaoCasaComSaidaDoMesmoValor() {
        usarBaseEmMemoria();
        manual(1L, "2026-11-05", "Aluguel", "1500.00", "SAIDA", false);
        FinanceiroImportacaoDto r = anexar("Banco Alfa", mov("2026-11-05", "PIX RECEBIDO FULANO TESTE", "1500.00"));
        assertEquals(1, r.getQtLancadas());
        assertEquals(0, r.getQtJaLancadas());
    }

    @Test
    void revisadoSemMarcaAvisaQueNaoAchou() {
        when(importacoes.marcarRevisado(5L)).thenReturn(0);
        assertThrows(NaoEncontradoException.class, () -> service.marcarRevisado(5L));
        when(importacoes.marcarRevisado(6L)).thenReturn(1);
        service.marcarRevisado(6L);
        verify(importacoes).marcarRevisado(6L);
    }

    @Test
    void similaridadeIgnoraPalavrasGenericasDoExtrato() {
        assertEquals(1.0, ConciliadorExtrato.similaridade("Mercado Exemplo", "COMPRA CARTAO MERCADO EXEMPLO 0312"));
        assertEquals(0.0, ConciliadorExtrato.similaridade("PIX ENVIADO LOJA", "PIX ENVIADO FARMACIA"));
        assertTrue(ConciliadorExtrato.mesmaConta(null, "Banco Alfa"));
        assertFalse(ConciliadorExtrato.mesmaConta("Banco Alfa", "Banco Beta"));
        assertEquals("Banco Alfa", FinanceiroImportacaoServiceImpl.conta("  Banco   Alfa "));
        assertEquals(null, FinanceiroImportacaoServiceImpl.conta("   "));
    }

    // ---------- SPEC-39 E14: transferência entre contas próprias, dois bancos fictícios ----------

    @Test
    void transferenciaDeUmBancoParaOOutroViraParForaDosTotais() {
        usarBaseEmMemoria();
        anexar("Banco Alfa", mov("2026-11-15", "TED ENVIADA MESMA TITULARIDADE", "-500.00"), mov("2026-11-15", "MERCADO EXEMPLO", "-80.00"));
        FinanceiroImportacaoDto r = anexar("Banco Beta", mov("2026-11-16", "TED RECEBIDA CONTA 1234", "500.00"));
        assertEquals(1, r.getQtTransferencias());
        assertEquals(0, r.getQtAClassificar());
        Long saida = base.get(0).getId();
        Long entrada = base.get(2).getId();
        verify(importacoes).parear(org.mockito.ArgumentMatchers.eq(entrada), org.mockito.ArgumentMatchers.eq(saida), any());
        verify(importacoes).parear(org.mockito.ArgumentMatchers.eq(saida), org.mockito.ArgumentMatchers.eq(entrada), any());
        FinanceiroAchadoDto achado = r.getAchados().get(0);
        assertEquals("TRANSFERENCIA", achado.getCdAchado());
        assertTrue(achado.getDsMotivo().startsWith("Saiu de Banco Alfa em 15/11/2026 e entrou em Banco Beta em 16/11/2026"));
    }

    @Test
    void oNomeDaPessoaNaDescricaoTambemIndicaTransferencia() {
        FinanceiroPessoa eu = new FinanceiroPessoa();
        eu.setId(3L);
        eu.setInAtivo(true);
        eu.setNmPessoa("Fulano Exemplo");
        when(financeiro.listarPessoas()).thenReturn(List.of(eu));
        usarBaseEmMemoria();
        anexar("Banco Beta", mov("2026-11-20", "PIX RECEBIDO FULANO EXEMPLO", "250.00"));
        FinanceiroImportacaoDto r = anexar("Banco Alfa", mov("2026-11-18", "ENVIO PARA FULANO", "-250.00"));
        assertEquals(1, r.getQtTransferencias());
    }

    @Test
    void naoPareiaCompraComEntradaNemMesmaContaNemForaDoPrazo() {
        usarBaseEmMemoria();
        anexar("Banco Alfa", mov("2026-11-03", "LOJA EXEMPLO", "-300.00"), mov("2026-11-04", "PIX ENVIADO", "-100.00"),
                mov("2026-11-05", "TED ENVIADA", "-700.00"));
        FinanceiroImportacaoDto r = anexar("Banco Alfa", mov("2026-11-03", "SALARIO EMPRESA EXEMPLO", "300.00"),
                mov("2026-11-04", "PIX RECEBIDO", "100.00"));
        assertEquals(0, r.getQtTransferencias());
        FinanceiroImportacaoDto beta = anexar("Banco Beta", mov("2026-11-10", "TED RECEBIDA", "700.00"));
        assertEquals(0, beta.getQtTransferencias());
        verify(importacoes, never()).parear(any(), any(), any());
    }

    @Test
    void naoETransferenciaSoltaOsDoisLados() {
        FinanceiroLancamento l = new FinanceiroLancamento();
        l.setId(70L);
        l.setCdTipo("SAIDA");
        l.setInTransferencia(true);
        l.setIdLancamentoPar(71L);
        FinanceiroLancamento par = new FinanceiroLancamento();
        par.setId(71L);
        par.setCdTipo("ENTRADA");
        when(financeiro.buscarLancamento(70L)).thenReturn(Optional.of(l));
        when(financeiro.buscarLancamento(71L)).thenReturn(Optional.of(par));
        service.desfazerTransferencia(70L);
        verify(importacoes).soltar(70L, 21L);
        verify(importacoes).soltar(71L, 20L);
        l.setInTransferencia(false);
        assertThrows(EntradaInvalidaException.class, () -> service.desfazerTransferencia(70L));
    }

    // ---------- SPEC-39 E15: categorias criadas a partir dos lançamentos ----------

    @Test
    void criaACategoriaQueFaltaEUsaNasProximasLinhas() {
        usarBaseEmMemoria();
        List<FinanceiroCategoria> criadas = new ArrayList<>();
        doAnswer(i -> {
            FinanceiroCategoria c = i.getArgument(0);
            criadas.add(c);
            return 60L + criadas.size();
        }).when(financeiro).inserirCategoria(any());
        FinanceiroImportacaoDto r = anexar("Banco Alfa", mov("2026-11-02", "DROGARIA EXEMPLO", "-35.90"), mov("2026-11-09", "DROGA RAIA LOJA 12", "-12.00"),
                mov("2026-11-10", "PETZ LOJA TESTE", "-99.00"), mov("2026-11-11", "LOJA SEM PISTA", "-10.00"));
        assertEquals(2, r.getQtCategoriasNovas());
        assertEquals("Saúde", criadas.get(0).getNmCategoria());
        assertEquals("SAIDA", criadas.get(0).getCdTipo());
        assertEquals("VARIAVEL_MEDIA", criadas.get(0).getCdProjecao());
        assertEquals("Pets", criadas.get(1).getNmCategoria());
        assertEquals(61L, base.get(0).getIdCategoria());
        assertEquals(61L, base.get(1).getIdCategoria());
        assertEquals(1, r.getQtAClassificar());
        assertEquals("CATEGORIA_NOVA", r.getAchados().get(0).getCdAchado());
    }

    @Test
    void categoriaQueAPessoaDesativouNaoVoltaSozinha() {
        FinanceiroCategoria saude = new FinanceiroCategoria();
        saude.setId(30L);
        saude.setNmCategoria("Saúde");
        saude.setCdTipo("SAIDA");
        saude.setInAtivo(false);
        when(financeiro.listarCategorias()).thenReturn(List.of(saude));
        usarBaseEmMemoria();
        FinanceiroImportacaoDto r = anexar("Banco Alfa", mov("2026-11-02", "DROGARIA EXEMPLO", "-35.90"));
        assertEquals(0, r.getQtCategoriasNovas());
        assertEquals(1, r.getQtAClassificar());
    }

    @Test
    void reconheceEntradasComunsParaCriar() {
        assertEquals("Estornos", CategorizadorExtrato.categoriaParaCriar(mov("2026-11-02", "ESTORNO COMPRA LOJA", "20.00")).orElseThrow().nome());
        assertEquals("Rendimentos", CategorizadorExtrato.categoriaParaCriar(mov("2026-11-02", "RENDIMENTO POUPANCA", "3.10")).orElseThrow().nome());
        assertEquals("Compras", CategorizadorExtrato.categoriaParaCriar(mov("2026-11-02", "MERCADO LIVRE PEDIDO", "-80.00")).orElseThrow().nome());
        assertFalse(CategorizadorExtrato.categoriaParaCriar(mov("2026-11-02", "LOJA SEM PISTA", "-10.00")).isPresent());
    }

    // ---------- revisão do Codex: manual só casa se combinar; Pix dos dois lados fica para confirmar ----------

    @Test
    void compraDiferenteNoMesmoValorDoManualNaoSomeFicaParaRevisar() {
        usarBaseEmMemoria();
        FinanceiroLancamento mercado = manual(1L, "2026-11-04", "Mercado", "100.00", "SAIDA", false);
        FinanceiroImportacaoDto r = anexar("Banco Alfa", mov("2026-11-04", "POSTO EXEMPLO", "-100.00"));
        assertEquals(0, r.getQtJaLancadas());
        assertEquals(1, r.getQtLancadas());
        assertEquals(1, r.getQtRevisar());
        assertFalse(mercado.getInRealizado());
        assertTrue(r.getAchados().stream().anyMatch(a -> "REVISAR".equals(a.getCdAchado()) && a.getDsMotivo().contains("feito à mão em 04/11/2026")));
    }

    @Test
    void manualSemDescricaoCombinaPeloNomeDaCategoria() {
        usarBaseEmMemoria();
        FinanceiroLancamento aluguel = manual(1L, "2026-11-05", null, "1500.00", "SAIDA", false);
        aluguel.setNmCategoria("Aluguel");
        FinanceiroImportacaoDto r = anexar("Banco Alfa", mov("2026-11-06", "PAGAMENTO ALUGUEL APTO", "-1500.00"));
        assertEquals(1, r.getQtJaLancadas());
        assertEquals(0, r.getQtLancadas());
        assertTrue(aluguel.getInRealizado());
    }

    @Test
    void pixDosDoisLadosSemSinalDeContaPropriaFicaComoPossivelTransferencia() {
        usarBaseEmMemoria();
        anexar("Banco Alfa", mov("2026-11-21", "PIX ENVIADO LOJA EXEMPLO", "-100.00"));
        FinanceiroImportacaoDto r = anexar("Banco Beta", mov("2026-11-21", "PIX RECEBIDO CLIENTE TESTE", "100.00"));
        assertEquals(0, r.getQtTransferencias());
        assertEquals(1, r.getQtRevisar());
        verify(importacoes, never()).parear(any(), any(), any());
        FinanceiroAchadoDto possivel = r.getAchados().stream().filter(a -> "TRANSFERENCIA_POSSIVEL".equals(a.getCdAchado())).findFirst().orElseThrow();
        assertEquals(base.get(0).getId(), possivel.getIdLancamentoPar());
        verify(importacoes).marcarRevisar(org.mockito.ArgumentMatchers.eq(possivel.getIdLancamento()), org.mockito.ArgumentMatchers.startsWith("Pode ser transferência"));
    }

    @Test
    void eTransferenciaPareiaSoSaidaEEntradaNoMesmoValor() {
        FinanceiroLancamento saida = new FinanceiroLancamento();
        saida.setId(80L);
        saida.setCdTipo("SAIDA");
        saida.setVlLancamento(new BigDecimal("100.00"));
        FinanceiroLancamento entrada = new FinanceiroLancamento();
        entrada.setId(81L);
        entrada.setCdTipo("ENTRADA");
        entrada.setVlLancamento(new BigDecimal("100.00"));
        when(financeiro.buscarLancamento(80L)).thenReturn(Optional.of(saida));
        when(financeiro.buscarLancamento(81L)).thenReturn(Optional.of(entrada));
        service.confirmarTransferencia(80L, 81L);
        verify(importacoes).parear(org.mockito.ArgumentMatchers.eq(80L), org.mockito.ArgumentMatchers.eq(81L), any());
        verify(importacoes).parear(org.mockito.ArgumentMatchers.eq(81L), org.mockito.ArgumentMatchers.eq(80L), any());
        entrada.setVlLancamento(new BigDecimal("99.00"));
        assertThrows(EntradaInvalidaException.class, () -> service.confirmarTransferencia(80L, 81L));
    }
}
