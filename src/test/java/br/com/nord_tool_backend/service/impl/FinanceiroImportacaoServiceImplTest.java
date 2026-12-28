package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.FinanceiroCategoria;
import br.com.nord_tool_backend.domain.FinanceiroImportacao;
import br.com.nord_tool_backend.domain.FinanceiroLancamento;
import br.com.nord_tool_backend.domain.FinanceiroMes;
import br.com.nord_tool_backend.domain.FinanceiroPessoa;
import br.com.nord_tool_backend.dto.FinanceiroImportacaoDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.repository.FinanceiroImportacaoRepository;
import br.com.nord_tool_backend.repository.FinanceiroProjecaoRepository;
import br.com.nord_tool_backend.repository.FinanceiroRegraCategoriaRepository;
import br.com.nord_tool_backend.repository.FinanceiroRepository;
import br.com.nord_tool_backend.security.EscopoDono;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.financeiro.importacao.LeitorExtrato;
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
        lidos.addAll(List.of(mov("2026-11-03", "PIX RECEBIDO FULANO TESTE", "1500.00"), mov("2026-11-04", "MERCADO EXEMPLO", "-87.40")));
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
}
