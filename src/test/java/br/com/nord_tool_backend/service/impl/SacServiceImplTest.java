package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.SacChamadoDto;
import br.com.nord_tool_backend.dto.SacImagemDto;
import br.com.nord_tool_backend.dto.SacMensagemDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.SacRespostaForm;
import br.com.nord_tool_backend.repository.SacRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.NotificacaoService;
import br.com.nord_tool_backend.service.SacService;
import br.com.nord_tool_backend.storage.ArmazenamentoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SacServiceImplTest {

    /** PNG mínimo válido (assinatura + IHDR) para passar no validador de imagem. */
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D, 'I', 'H', 'D', 'R', 0, 0, 0, 1, 0, 0, 0, 1, 8, 2, 0, 0, 0};

    private SacRepository repository;
    private AutorizacaoService autorizacao;
    private ArmazenamentoService armazenamento;
    private NotificacaoService notificacoes;
    private SacServiceImpl service;
    /** "Agora" dos testes: 16/12/2026 10:00 em Brasília. */
    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 16, 10, 0);
    private static final ZoneId SP = ZoneId.of("America/Sao_Paulo");
    private final UsuarioAutenticado pessoa = new UsuarioAutenticado(5L, "p@obra.com", "COLABORADOR", Collections.emptyMap(), 0, Instant.now());
    private final UsuarioAutenticado adm = new UsuarioAutenticado(1L, "a@obra.com", "ADMIN", Collections.singletonMap(Modulo.SAC, Acao.ADMIN), 0, Instant.now());

    @BeforeEach
    void preparar() {
        repository = mock(SacRepository.class);
        autorizacao = mock(AutorizacaoService.class);
        armazenamento = mock(ArmazenamentoService.class);
        notificacoes = mock(NotificacaoService.class);
        service = new SacServiceImpl(repository, autorizacao, armazenamento, notificacoes, Clock.fixed(AGORA.atZone(SP).toInstant(), SP));
        when(repository.imagens(any())).thenReturn(Collections.emptyList());
    }

    private static SacChamadoDto chamado(long id, long dono, String status) {
        SacChamadoDto c = new SacChamadoDto();
        c.setId(id);
        c.setIdUsuario(dono);
        c.setCdStatus(status);
        return c;
    }

    @Test
    void qualquerPessoaLogadaAbreChamadoComPrints() {
        when(autorizacao.exigirAutenticado()).thenReturn(pessoa);
        when(repository.inserir(eq(5L), eq("Botão novo"), eq("Quero um botão"), eq("/gestao/financeiro"), eq("ERRO"))).thenReturn(10L);
        when(armazenamento.salvar(any(), any(), any())).thenReturn(100L, 101L);
        when(repository.buscar(10L)).thenReturn(Optional.of(chamado(10, 5, "ABERTO")));

        service.abrir("  Botão novo ", "Quero um botão", "/gestao/financeiro", "erro",
                Arrays.asList(new SacService.Anexo("a.png", PNG), new SacService.Anexo("b.png", PNG)));

        verify(repository).inserirImagem(10L, 100L, 1);
        verify(repository).inserirImagem(10L, 101L, 2);
    }

    @Test
    void chamadoSemTituloOuComPrintsDemaisNaoEntra() {
        when(autorizacao.exigirAutenticado()).thenReturn(pessoa);
        assertThrows(EntradaInvalidaException.class, () -> service.abrir(" ", "x", null, null, Collections.emptyList()));
        List<SacService.Anexo> muitos = Collections.nCopies(7, new SacService.Anexo("a.png", PNG));
        assertThrows(EntradaInvalidaException.class, () -> service.abrir("t", "x", null, null, muitos));
        assertThrows(EntradaInvalidaException.class, () -> service.abrir("t", "x", null, "URGENTE", Collections.emptyList()));
        verify(repository, never()).inserir(anyLong(), any(), any(), any(), any());
    }

    @Test
    void pessoaVeSoOsDelaEOAdmVeTodos() {
        when(autorizacao.exigirAutenticado()).thenReturn(pessoa);
        when(autorizacao.exigir(Modulo.SAC, Acao.ADMIN)).thenReturn(adm);
        service.listar(false);
        verify(repository).listar(5L);
        verify(repository).concluidos(5L, null, SacServiceImpl.PAGINA_CONCLUIDOS);
        service.listar(true);
        verify(repository).listar(isNull());
        verify(repository).concluidos(null, null, SacServiceImpl.PAGINA_CONCLUIDOS);
    }

    @Test
    void quemAbriuSoExcluiEnquantoAberto() {
        when(autorizacao.exigirAutenticado()).thenReturn(pessoa);
        when(repository.buscar(10L)).thenReturn(Optional.of(chamado(10, 5, "EM_ANDAMENTO")));
        assertThrows(NegocioException.class, () -> service.excluir(10L));
        when(repository.buscar(11L)).thenReturn(Optional.of(chamado(11, 9, "ABERTO")));
        assertThrows(NaoEncontradoException.class, () -> service.excluir(11L));
        when(repository.buscar(12L)).thenReturn(Optional.of(chamado(12, 5, "ABERTO")));
        when(repository.arquivos(12L)).thenReturn(Collections.singletonList(300L));
        service.excluir(12L);
        verify(repository).excluir(12L);
        verify(armazenamento).apagar(300L);
    }

    @Test
    void printDeOutraPessoaSoParaOAdm() {
        SacImagemDto img = new SacImagemDto();
        img.setId(7L);
        img.setIdChamado(10L);
        img.setIdArquivo(70L);
        img.setIdUsuario(9L);
        when(repository.imagem(7L)).thenReturn(Optional.of(img));
        when(autorizacao.exigirAutenticado()).thenReturn(pessoa);
        assertThrows(AcessoNegadoException.class, () -> service.baixarImagem(7L));
        when(autorizacao.exigirAutenticado()).thenReturn(adm);
        assertEquals(70L, service.baixarImagem(7L).getVersao());
        verify(armazenamento, times(1)).abrir(70L);
        verify(repository, never()).inserirImagem(anyLong(), anyLong(), anyInt());
    }

    @Test
    void novidadesDaPessoaEAbertosSoParaOAdm() {
        when(autorizacao.exigirAutenticado()).thenReturn(pessoa);
        when(repository.novidades(5L)).thenReturn(Collections.singletonList(chamado(10, 5, "RESOLVIDO")));
        assertEquals(1, service.novidades().getChamados().size());
        assertEquals(null, service.novidades().getAbertos());
        verify(repository, never()).abertos();
        when(autorizacao.exigirAutenticado()).thenReturn(adm);
        when(repository.abertos()).thenReturn(3);
        assertEquals(Integer.valueOf(3), service.novidades().getAbertos());
    }

    @Test
    void marcarVistoSoOsDaPropriaPessoa() {
        when(autorizacao.exigirAutenticado()).thenReturn(pessoa);
        service.marcarVistos(Arrays.asList(10L, 11L));
        verify(repository).marcarVistos(5L, Arrays.asList(10L, 11L));
        service.marcarVistos(Collections.emptyList());
        verify(repository, times(1)).marcarVistos(anyLong(), any());
    }

    // ---------------------------------------------------------------- v6 (pack P4)

    private static SacChamadoDto respondido(long id, long dono, String status, String resposta) {
        SacChamadoDto c = chamado(id, dono, status);
        c.setTxResposta(resposta);
        c.setIdUsuarioResposta(1L);
        c.setNmTitulo("Filtro por obra");
        return c;
    }

    private static SacRespostaForm resposta(String status, String texto) {
        SacRespostaForm f = new SacRespostaForm();
        f.setCdStatus(status);
        f.setTxResposta(texto);
        return f;
    }

    private static SacMensagemDto mensagem(long idChamado, long idUsuario, String texto) {
        SacMensagemDto m = new SacMensagemDto();
        m.setId(idChamado * 100);
        m.setIdChamado(idChamado);
        m.setIdUsuario(idUsuario);
        m.setTxMensagem(texto);
        return m;
    }

    @Test
    void esteiraVemInteiraEConcluidosPorPagina() {
        when(autorizacao.exigirAutenticado()).thenReturn(pessoa);
        when(autorizacao.exigir(Modulo.SAC, Acao.ADMIN)).thenReturn(adm);
        when(repository.listar(isNull())).thenReturn(Arrays.asList(chamado(1, 5, "ABERTO"), chamado(2, 6, "EM_ANDAMENTO")));
        when(repository.concluidos(null, null, SacServiceImpl.PAGINA_CONCLUIDOS)).thenReturn(Collections.singletonList(chamado(3, 5, "RESOLVIDO")));
        List<SacChamadoDto> lista = service.listar(true);
        assertEquals(Arrays.asList(1L, 2L, 3L), Arrays.asList(lista.get(0).getId(), lista.get(1).getId(), lista.get(2).getId()));

        when(repository.concluidos(5L, 40L, SacServiceImpl.PAGINA_CONCLUIDOS)).thenReturn(Collections.singletonList(chamado(30, 5, "RECUSADO")));
        assertEquals(1, service.concluidos(false, 40L).size());
        service.concluidos(true, 40L);
        verify(repository).concluidos(null, 40L, SacServiceImpl.PAGINA_CONCLUIDOS);
    }

    @Test
    void chamadoNovoAvisaOsAdministradores() {
        when(autorizacao.exigirAutenticado()).thenReturn(pessoa);
        when(repository.inserir(eq(5L), eq("Tela trava"), eq("Ao salvar"), isNull(), eq("MELHORIA"))).thenReturn(10L);
        SacChamadoDto c = chamado(10, 5, "ABERTO");
        c.setNmTitulo("Tela trava");
        when(repository.buscar(10L)).thenReturn(Optional.of(c));
        service.abrir("Tela trava", "Ao salvar", null, " ", Collections.emptyList());
        verify(notificacoes).sacAberto(10L, "Tela trava", pessoa);
    }

    @Test
    void recusarSemMotivoNaoPassa() {
        when(autorizacao.exigir(Modulo.SAC, Acao.ADMIN)).thenReturn(adm);
        when(repository.buscar(10L)).thenReturn(Optional.of(chamado(10, 5, "ABERTO")));
        EntradaInvalidaException e = assertThrows(EntradaInvalidaException.class, () -> service.responder(10L, resposta("RECUSADO", "  ")));
        assertEquals("Diga por que o chamado foi recusado", e.getMessage());
        verify(repository, never()).responder(anyLong(), any(), any(), any());
        verify(notificacoes, never()).sacRespondido(any(), any(), any(), any(), any());
    }

    @Test
    void recusarComMotivoGravaNaConversaEAvisa() {
        when(autorizacao.exigir(Modulo.SAC, Acao.ADMIN)).thenReturn(adm);
        when(repository.buscar(10L)).thenReturn(Optional.of(chamado(10, 5, "ABERTO")), Optional.of(respondido(10, 5, "RECUSADO", "Já existe em Filtros")));
        when(repository.responder(10L, "RECUSADO", "Já existe em Filtros", 1L)).thenReturn(1);
        service.responder(10L, resposta("RECUSADO", " Já existe em Filtros "));
        verify(repository).inserirMensagem(10L, 1L, "Já existe em Filtros");
        verify(notificacoes).sacRespondido(5L, 10L, "Filtro por obra", "RECUSADO", adm);
    }

    @Test
    void mudarSoOStatusMantemAUltimaRespostaENaoCriaMensagem() {
        when(autorizacao.exigir(Modulo.SAC, Acao.ADMIN)).thenReturn(adm);
        when(repository.buscar(10L)).thenReturn(Optional.of(respondido(10, 5, "ABERTO", "Vou ver")));
        when(repository.responder(10L, "EM_ANDAMENTO", null, 1L)).thenReturn(1);
        service.responder(10L, resposta("EM_ANDAMENTO", ""));
        verify(repository).responder(10L, "EM_ANDAMENTO", null, 1L);
        verify(repository, never()).inserirMensagem(anyLong(), anyLong(), anyString());
    }

    @Test
    void salvarSemMudancaNaoAvisaDeNovo() {
        when(autorizacao.exigir(Modulo.SAC, Acao.ADMIN)).thenReturn(adm);
        when(repository.buscar(10L)).thenReturn(Optional.of(respondido(10, 5, "RESOLVIDO", "Feito")));
        SacChamadoDto c = service.responder(10L, resposta("RESOLVIDO", "Feito"));
        assertEquals("Feito", c.getTxResposta());
        // Já recusado e sem texto novo: também é "sem mudança", sem pedir o motivo de novo.
        when(repository.buscar(11L)).thenReturn(Optional.of(respondido(11, 5, "RECUSADO", "Duplicado")));
        service.responder(11L, resposta("RECUSADO", null));
        verify(repository, never()).responder(anyLong(), any(), any(), any());
        verify(repository, never()).inserirMensagem(anyLong(), anyLong(), anyString());
        verify(notificacoes, never()).sacRespondido(any(), any(), any(), any(), any());
    }

    @Test
    void responderChamadoQueSumiuDaNaoEncontrado() {
        when(autorizacao.exigir(Modulo.SAC, Acao.ADMIN)).thenReturn(adm);
        when(repository.buscar(10L)).thenReturn(Optional.of(chamado(10, 5, "ABERTO")));
        assertThrows(NaoEncontradoException.class, () -> service.responder(10L, resposta("RESOLVIDO", "ok")));
        assertThrows(EntradaInvalidaException.class, () -> service.responder(10L, resposta("RESOLVIDO", "x".repeat(4001))));
    }

    @Test
    void respondeOProprioChamadoSemAvisar() {
        when(autorizacao.exigir(Modulo.SAC, Acao.ADMIN)).thenReturn(adm);
        when(repository.buscar(10L)).thenReturn(Optional.of(chamado(10, 1, "ABERTO")));
        when(repository.responder(10L, "RESOLVIDO", null, 1L)).thenReturn(1);
        service.responder(10L, resposta("RESOLVIDO", null));
        verify(notificacoes, never()).sacRespondido(any(), any(), any(), any(), any());
    }

    @Test
    void quemAbriuEscreveNaConversaEOsAdministradoresSaoAvisados() {
        when(autorizacao.exigirAutenticado()).thenReturn(pessoa);
        SacChamadoDto c = chamado(10, 5, "EM_ANDAMENTO");
        c.setNmTitulo("Filtro por obra");
        when(repository.buscar(10L)).thenReturn(Optional.of(c));
        service.enviarMensagem(10L, " Ainda some no celular ");
        verify(repository).inserirMensagem(10L, 5L, "Ainda some no celular");
        verify(repository, never()).responder(anyLong(), any(), any(), any());
        verify(notificacoes).sacMensagem(5L, 10L, "Filtro por obra", "Ainda some no celular", pessoa);
    }

    @Test
    void mensagemDoAdministradorViraRespostaEAvisaQuemAbriu() {
        when(autorizacao.exigirAutenticado()).thenReturn(adm);
        when(repository.buscar(10L)).thenReturn(Optional.of(respondido(10, 5, "RESOLVIDO", "Feito")));
        service.enviarMensagem(10L, "Pode testar?");
        verify(repository).inserirMensagem(10L, 1L, "Pode testar?");
        verify(repository).responder(10L, "RESOLVIDO", "Pode testar?", 1L);
        verify(notificacoes).sacMensagem(5L, 10L, "Filtro por obra", "Pode testar?", adm);
    }

    @Test
    void mensagemRepetidaEmSeguidaNaoEntraDuasVezes() {
        when(autorizacao.exigirAutenticado()).thenReturn(pessoa);
        when(repository.buscar(10L)).thenReturn(Optional.of(chamado(10, 5, "ABERTO")));
        when(repository.mensagens(Collections.singletonList(10L))).thenReturn(Collections.singletonList(mensagem(10, 5, "Ainda some")));
        SacChamadoDto c = service.enviarMensagem(10L, "Ainda some");
        assertEquals(1, c.getMensagens().size());
        verify(repository, never()).inserirMensagem(anyLong(), anyLong(), anyString());
        verify(notificacoes, never()).sacMensagem(any(), any(), any(), any(), any());
    }

    @Test
    void conversaSoParaQuemAbriuOuAdministraEFechadaNosConcluidos() {
        when(autorizacao.exigirAutenticado()).thenReturn(pessoa);
        when(repository.buscar(11L)).thenReturn(Optional.of(chamado(11, 9, "ABERTO")));
        assertThrows(NaoEncontradoException.class, () -> service.enviarMensagem(11L, "oi"));
        when(repository.buscar(12L)).thenReturn(Optional.of(chamado(12, 5, "RESOLVIDO")));
        assertThrows(NegocioException.class, () -> service.enviarMensagem(12L, "oi"));
        when(repository.buscar(13L)).thenReturn(Optional.of(chamado(13, 5, "RECUSADO")));
        assertThrows(NegocioException.class, () -> service.enviarMensagem(13L, "oi"));
        when(repository.buscar(14L)).thenReturn(Optional.of(chamado(14, 5, "ABERTO")));
        assertThrows(EntradaInvalidaException.class, () -> service.enviarMensagem(14L, "   "));
        verify(repository, never()).inserirMensagem(anyLong(), anyLong(), anyString());
    }

    @Test
    void respostaAntigaApareceComoPrimeiraMensagem() {
        when(autorizacao.exigirAutenticado()).thenReturn(pessoa);
        SacChamadoDto antigo = respondido(20, 5, "RESOLVIDO", "Feito na versão de ontem");
        antigo.setNmUsuarioResposta("Nicolas");
        antigo.setDhAtualizacao(LocalDateTime.of(2026, 11, 20, 9, 0));
        SacChamadoDto comConversa = respondido(21, 5, "RESOLVIDO", "Feito");
        when(repository.concluidos(5L, null, SacServiceImpl.PAGINA_CONCLUIDOS)).thenReturn(Arrays.asList(antigo, comConversa));
        when(repository.mensagens(Arrays.asList(20L, 21L))).thenReturn(Arrays.asList(mensagem(21, 5, "Pode ver?"), mensagem(21, 1, "Feito")));

        List<SacChamadoDto> lista = service.listar(false);

        SacMensagemDto primeira = lista.get(0).getMensagens().get(0);
        assertEquals("Feito na versão de ontem", primeira.getTxMensagem());
        assertEquals("Nicolas", primeira.getNmUsuario());
        assertEquals(LocalDateTime.of(2026, 11, 20, 9, 0), primeira.getDhEnvio());
        assertEquals(2, lista.get(1).getMensagens().size());
    }

    @Test
    void donoReabreDentroDoPrazoComOMotivo() {
        when(autorizacao.exigirAutenticado()).thenReturn(pessoa);
        SacChamadoDto c = respondido(10, 5, "RESOLVIDO", "Feito");
        c.setDhAtualizacao(AGORA.minusDays(6));
        when(repository.buscar(10L)).thenReturn(Optional.of(c));
        when(repository.reabrir(10L)).thenReturn(1);
        service.reabrir(10L, " Ainda some no celular ");
        verify(repository).reabrir(10L);
        verify(repository).inserirMensagem(10L, 5L, "Ainda some no celular");
        verify(notificacoes).sacReaberto(10L, "Filtro por obra", pessoa);
    }

    @Test
    void naoReabreForaDoPrazoNemSemMotivoNemDeOutraPessoa() {
        when(autorizacao.exigirAutenticado()).thenReturn(pessoa);
        SacChamadoDto velho = respondido(10, 5, "RESOLVIDO", "Feito");
        velho.setDhAtualizacao(AGORA.minusDays(8));
        when(repository.buscar(10L)).thenReturn(Optional.of(velho));
        NegocioException e = assertThrows(NegocioException.class, () -> service.reabrir(10L, "não resolveu"));
        assertTrue(e.getMessage().contains("7 dias"));

        SacChamadoDto recente = respondido(11, 5, "RESOLVIDO", "Feito");
        recente.setDhAtualizacao(AGORA.minusDays(1));
        when(repository.buscar(11L)).thenReturn(Optional.of(recente));
        assertThrows(EntradaInvalidaException.class, () -> service.reabrir(11L, " "));
        when(repository.buscar(12L)).thenReturn(Optional.of(respondido(12, 9, "RESOLVIDO", "Feito")));
        assertThrows(NaoEncontradoException.class, () -> service.reabrir(12L, "não resolveu"));
        when(repository.buscar(13L)).thenReturn(Optional.of(respondido(13, 5, "RECUSADO", "Duplicado")));
        assertThrows(NegocioException.class, () -> service.reabrir(13L, "não resolveu"));
        // Outra aba já reabriu: o banco não acha mais o chamado resolvido.
        when(repository.buscar(14L)).thenReturn(Optional.of(recente));
        when(repository.reabrir(14L)).thenReturn(0);
        assertThrows(NegocioException.class, () -> service.reabrir(14L, "não resolveu"));

        verify(repository, never()).inserirMensagem(anyLong(), anyLong(), anyString());
        verify(notificacoes, never()).sacReaberto(any(), any(), any());
    }

    @Test
    void administradorNaoExcluiChamadoRespondido() {
        when(autorizacao.exigirAutenticado()).thenReturn(adm);
        when(repository.buscar(10L)).thenReturn(Optional.of(respondido(10, 5, "RESOLVIDO", "Feito")));
        NegocioException e = assertThrows(NegocioException.class, () -> service.excluir(10L));
        assertEquals("Chamado já respondido: use Recusar", e.getMessage());
        SacChamadoDto soStatus = chamado(11, 5, "EM_ANDAMENTO");
        soStatus.setIdUsuarioResposta(1L);
        when(repository.buscar(11L)).thenReturn(Optional.of(soStatus));
        assertThrows(NegocioException.class, () -> service.excluir(11L));
        verify(repository, never()).excluir(anyLong());

        // Spam ou duplicado ainda aberto e sem resposta: o administrador exclui.
        when(repository.buscar(12L)).thenReturn(Optional.of(chamado(12, 5, "ABERTO")));
        when(repository.arquivos(12L)).thenReturn(Collections.emptyList());
        service.excluir(12L);
        verify(repository).excluir(12L);
    }

    @Test
    void quemAbriuNaoExcluiChamadoReabertoComResposta() {
        when(autorizacao.exigirAutenticado()).thenReturn(pessoa);
        when(repository.buscar(10L)).thenReturn(Optional.of(respondido(10, 5, "ABERTO", "Feito")));
        assertThrows(NegocioException.class, () -> service.excluir(10L));
        verify(repository, never()).excluir(anyLong());
    }

    @Test
    void servicoDeProducaoUsaORelogioDeBrasilia() {
        SacServiceImpl producao = new SacServiceImpl(repository, autorizacao, armazenamento, notificacoes);
        when(autorizacao.exigirAutenticado()).thenReturn(pessoa);
        SacChamadoDto c = respondido(10, 5, "RESOLVIDO", "Feito");
        c.setDhAtualizacao(null);
        when(repository.buscar(10L)).thenReturn(Optional.of(c));
        when(repository.reabrir(10L)).thenReturn(1);
        assertSame(c, producao.reabrir(10L, "não resolveu"));
    }
}
