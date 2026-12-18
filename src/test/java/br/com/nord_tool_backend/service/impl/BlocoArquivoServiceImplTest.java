package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.BlocoArquivoDto;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.BlocoArquivoForm;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.repository.BlocoArquivoRepository;
import br.com.nord_tool_backend.repository.CompartilhamentoRepository;
import br.com.nord_tool_backend.service.BlocoVersaoGuardaService;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BlocoArquivoServiceImplTest {

    private static final Long EU = 7L;
    private BlocoArquivoRepository repository;
    private BlocoArquivoServiceImpl service;
    private AutorizacaoService autorizacao;
    private CompartilhamentoRepository compartilhamentos;
    private BlocoVersaoGuardaService versoes;

    @BeforeEach
    void setUp() {
        repository = mock(BlocoArquivoRepository.class);
        autorizacao = mock(AutorizacaoService.class);
        when(autorizacao.exigir(org.mockito.ArgumentMatchers.any(br.com.nord_tool_backend.security.Modulo.class), org.mockito.ArgumentMatchers.any(br.com.nord_tool_backend.security.Acao.class))).thenReturn(new UsuarioAutenticado(EU, "eu@obra.com", "USUARIO",
                Collections.emptyMap(), 0, Instant.now()));
        compartilhamentos = mock(CompartilhamentoRepository.class);
        versoes = mock(BlocoVersaoGuardaService.class);
        service = new BlocoArquivoServiceImpl(repository, autorizacao, new JsonMapper(), compartilhamentos, versoes);
        when(repository.buscar(1L, EU)).thenReturn(Optional.of(arquivo(1L, "PLANILHA")));
        when(repository.buscar(2L, EU)).thenReturn(Optional.of(arquivo(2L, "DOCUMENTO")));
        when(repository.dono(1L)).thenReturn(Optional.of(EU));
        when(repository.dono(2L)).thenReturn(Optional.of(EU));
        when(repository.dono(9L)).thenReturn(Optional.empty());
    }

    private static BlocoArquivoDto arquivo(Long id, String tipo) {
        BlocoArquivoDto a = new BlocoArquivoDto();
        a.setId(id);
        a.setCdTipo(tipo);
        a.setNmTitulo("Orçamento");
        a.setCdCor("#16a34a");
        a.setNrVersao(1);
        a.setConteudo("[]");
        return a;
    }

    private static BlocoArquivoForm form(String tipo, String titulo, String conteudo, Integer versao) {
        BlocoArquivoForm f = new BlocoArquivoForm();
        f.setCdTipo(tipo);
        f.setNmTitulo(titulo);
        f.setConteudo(conteudo);
        f.setNrVersao(versao);
        return f;
    }

    @Test
    void listaEAbreSoOsMeus() {
        when(repository.listar(EU)).thenReturn(List.of(arquivo(1L, "PLANILHA")));
        assertEquals(1, service.listar().size());
        assertEquals("DONO", service.listar().get(0).getCdNivel());
        BlocoArquivoDto aberto = service.abrir(1L);
        assertEquals("[]", aberto.getConteudo());
        assertEquals(Boolean.TRUE, aberto.getFlProprio());
        assertThrows(NaoEncontradoException.class, () -> service.abrir(9L));
    }

    @Test
    void criaPlanilhaComCorPadraoENomeAparado() {
        when(repository.inserir(EU, "PLANILHA", "Orçamento", "#16a34a", "")).thenReturn(1L);
        assertEquals(1L, service.criar(form("PLANILHA", "  Orçamento ", null, null)).getId());
        when(repository.inserir(EU, "DOCUMENTO", "Ata", "#2563eb", "<p>oi</p>")).thenReturn(2L);
        assertEquals(2L, service.criar(form("DOCUMENTO", "Ata", "<p>oi</p>", null)).getId());
    }

    @Test
    void criarComTipoErradoNomeVazioOuNoLimite() {
        BlocoArquivoForm tipo = form("PDF", "x", null, null);
        assertThrows(EntradaInvalidaException.class, () -> service.criar(tipo));
        BlocoArquivoForm nome = form("PLANILHA", "   ", null, null);
        assertThrows(EntradaInvalidaException.class, () -> service.criar(nome));
        when(repository.contar(EU)).thenReturn(BlocoArquivoServiceImpl.MAX_ARQUIVOS);
        BlocoArquivoForm cheio = form("PLANILHA", "x", null, null);
        assertThrows(NegocioException.class, () -> service.criar(cheio));
        verify(repository, never()).inserir(any(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void salvaConteudoEVoltaSemOConteudo() {
        when(repository.alterar(1L, EU, "Orçamento", "#16a34a", "[{\"name\":\"Aba1\"}]", 1)).thenReturn(1);
        BlocoArquivoDto r = service.salvar(1L, form(null, null, "[{\"name\":\"Aba1\"}]", 1));
        assertNull(r.getConteudo());
    }

    @Test
    void renomearSemMexerNoConteudo() {
        when(repository.alterar(eq(1L), eq(EU), eq("Custos"), eq("#16a34a"), isNull(), eq(1))).thenReturn(1);
        assertEquals(1L, service.salvar(1L, form(null, "Custos", null, 1)).getId());
    }

    @Test
    void salvarSemVersaoOuVersaoVelha() {
        BlocoArquivoForm sem = form(null, null, "[]", null);
        assertThrows(EntradaInvalidaException.class, () -> service.salvar(1L, sem));
        when(repository.alterar(eq(1L), eq(EU), anyString(), anyString(), any(), anyInt())).thenReturn(0);
        BlocoArquivoForm velha = form(null, null, "[]", 1);
        assertThrows(ConflitoException.class, () -> service.salvar(1L, velha));
    }

    @Test
    void planilhaPrecisaSerJson() {
        assertThrows(EntradaInvalidaException.class, () -> service.conteudo("PLANILHA", "{quebrado"));
        assertThrows(EntradaInvalidaException.class, () -> service.conteudo("PLANILHA", "42"));
        assertEquals("", service.conteudo("PLANILHA", ""));
        String grande = "[\"" + "x".repeat(BlocoArquivoServiceImpl.MAX_PLANILHA) + "\"]";
        assertThrows(EntradaInvalidaException.class, () -> service.conteudo("PLANILHA", grande));
    }

    @Test
    void documentoSemScriptNemEventoETamanho() {
        assertThrows(EntradaInvalidaException.class, () -> service.conteudo("DOCUMENTO", "<p onclick=\"x\">a</p>"));
        assertThrows(EntradaInvalidaException.class, () -> service.conteudo("DOCUMENTO", "<script>a</script>"));
        String grande = "x".repeat(BlocoArquivoServiceImpl.MAX_DOCUMENTO + 1);
        assertThrows(EntradaInvalidaException.class, () -> service.conteudo("DOCUMENTO", grande));
        assertEquals("<p><b>ok</b></p>", service.conteudo("DOCUMENTO", "<p><b>ok</b></p>"));
    }

    @Test
    void excluiSoODoDonoEApagaCompartilhamentosEVersoes() {
        service.excluir(2L);
        verify(compartilhamentos).removerDoRecurso("ARQUIVO_BLOCO", 2L);
        verify(versoes).apagar(BlocoVersaoGuardaService.ARQUIVO_BLOCO, 2L);
        verify(repository).excluir(2L, EU);
    }

    // ---------- compartilhamento v2 ----------

    private static final Long DONO = 3L;

    /** Documento 5 é do DONO e foi compartilhado comigo no nível dado (ou não foi, com nulo). */
    private void compartilhado(String nivel) {
        BlocoArquivoDto doc = arquivo(5L, "DOCUMENTO");
        doc.setConteudo("<p>texto longo do Caderno do Estúdio</p>");
        when(repository.dono(5L)).thenReturn(Optional.of(DONO));
        when(repository.buscar(5L, DONO)).thenReturn(Optional.of(doc));
        when(compartilhamentos.nivel("ARQUIVO_BLOCO", 5L, EU)).thenReturn(Optional.ofNullable(nivel));
        when(compartilhamentos.nomeDoUsuario(DONO)).thenReturn(Optional.of("Rodolfo"));
    }

    @Test
    void listaOsCompartilhadosComigo() {
        BlocoArquivoDto deOutro = arquivo(5L, "DOCUMENTO");
        deOutro.setFlProprio(false);
        when(repository.listarCompartilhados(EU)).thenReturn(List.of(deOutro));
        assertEquals(List.of(deOutro), service.listarCompartilhados());
    }

    @Test
    void quemSoVeAbreMasNaoSalva() {
        compartilhado("VER");
        BlocoArquivoDto a = service.abrir(5L);
        assertEquals("VER", a.getCdNivel());
        assertEquals("Rodolfo", a.getNmDono());
        assertEquals(Boolean.FALSE, a.getFlProprio());
        BlocoArquivoForm f = form(null, null, "<p>x</p>", 1);
        assertThrows(AcessoNegadoException.class, () -> service.salvar(5L, f));
        verify(repository, never()).alterar(any(), any(), any(), any(), any(), anyInt());
    }

    @Test
    void semAcessoNaoRevelaQueOArquivoExiste() {
        compartilhado(null);
        assertThrows(NaoEncontradoException.class, () -> service.abrir(5L));
    }

    @Test
    void quemEditaSalvaNoArquivoDoDonoEGuardaAVersaoAnterior() {
        compartilhado("EDITAR");
        when(repository.alterar(5L, DONO, "Orçamento", "#16a34a", "<p>curto</p>", 1)).thenReturn(1);
        BlocoArquivoDto r = service.salvar(5L, form(null, null, "<p>curto</p>", 1));
        assertEquals("EDITAR", r.getCdNivel());
        assertNull(r.getConteudo());
        verify(versoes).antesDeSalvar(eq(BlocoVersaoGuardaService.ARQUIVO_BLOCO), eq(5L), eq(1),
                eq("<p>texto longo do Caderno do Estúdio</p>"), eq("<p>curto</p>"), any(UsuarioAutenticado.class),
                eq(BlocoArquivoServiceImpl.VERSOES_DOCUMENTO));
    }

    @Test
    void quemEditaNaoRenomeiaNemExclui() {
        compartilhado("EDITAR");
        BlocoArquivoForm nome = form(null, "Outro nome", null, 1);
        assertThrows(AcessoNegadoException.class, () -> service.salvar(5L, nome));
        assertThrows(AcessoNegadoException.class, () -> service.excluir(5L));
        verify(repository, never()).excluir(any(), any());
    }

    @Test
    void versaoVelhaNaoGuardaVersaoENaoSalva() {
        when(repository.alterar(eq(1L), eq(EU), anyString(), anyString(), any(), anyInt())).thenReturn(0);
        BlocoArquivoForm velha = form(null, null, "[{\"a\":1}]", 0);
        assertThrows(ConflitoException.class, () -> service.salvar(1L, velha));
        verify(versoes, never()).antesDeSalvar(any(), any(), anyInt(), any(), any(), any(), anyInt());
    }

    @Test
    void planilhaGuardaMenosVersoes() {
        when(repository.alterar(eq(1L), eq(EU), anyString(), anyString(), any(), anyInt())).thenReturn(1);
        service.salvar(1L, form(null, null, "[{\"a\":1}]", 1));
        verify(versoes).antesDeSalvar(eq(BlocoVersaoGuardaService.ARQUIVO_BLOCO), eq(1L), eq(1), eq("[]"), eq("[{\"a\":1}]"),
                any(UsuarioAutenticado.class), eq(BlocoArquivoServiceImpl.VERSOES_PLANILHA));
    }

    @Test
    void textoComumComOnlineOuJavascriptSalva() {
        assertEquals("<p>modo online = sim; use javascript: só no exemplo</p>",
                service.conteudo("DOCUMENTO", "<p>modo online = sim; use javascript: só no exemplo</p>"));
        assertThrows(EntradaInvalidaException.class, () -> service.conteudo("DOCUMENTO", "<a href=\"javascript:alert(1)\">x</a>"));
        assertThrows(EntradaInvalidaException.class, () -> service.conteudo("DOCUMENTO", "<p title=\"a>b\" onclick=\"x\">a</p>"));
    }

    @Test
    void verExigeOModuloBlocoNotasComLeitura() {
        try {
            service.listar();
        } catch (RuntimeException ignorado) {
            // só interessa o acesso pedido
        }
        org.mockito.Mockito.verify(autorizacao, org.mockito.Mockito.atLeastOnce())
                .exigir(br.com.nord_tool_backend.security.Modulo.BLOCO_NOTAS, br.com.nord_tool_backend.security.Acao.LEITURA);
    }
}
