package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.Usuario;
import br.com.nord_tool_backend.dto.GamesBanimentoDto;
import br.com.nord_tool_backend.dto.GamesDenunciaDto;
import br.com.nord_tool_backend.dto.GamesRecursoDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.GamesDecisaoRecursoForm;
import br.com.nord_tool_backend.form.GamesDenunciaForm;
import br.com.nord_tool_backend.form.GamesRevisaoForm;
import br.com.nord_tool_backend.repository.GamesModeracaoRepository;
import br.com.nord_tool_backend.repository.UsuarioRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GamesModeracaoServiceImplTest {
    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 19, 10, 0);
    private final AutorizacaoService autorizacao = mock(AutorizacaoService.class);
    private final GamesModeracaoRepository moderacao = mock(GamesModeracaoRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final Clock clock = Clock.fixed(AGORA.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
    private GamesModeracaoServiceImpl service;

    private static UsuarioAutenticado pessoa(long id) {
        return new UsuarioAutenticado(id, "p@obra.com", "USUARIO", Collections.emptyMap(), 0, Instant.now());
    }

    private static GamesDenunciaForm denuncia(long denunciado, String local) {
        GamesDenunciaForm f = new GamesDenunciaForm();
        f.setIdDenunciado(denunciado);
        f.setLocal(local);
        f.setSala("ABC123");
        f.setMotivo("ASSEDIO");
        f.setDetalhe("  ");
        return f;
    }

    private void existe(long id, boolean ativo) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setInAtivo(ativo);
        when(usuarios.buscarPorId(id)).thenReturn(Optional.of(u));
    }

    private static GamesRevisaoForm revisao(boolean procede, int dias) {
        GamesRevisaoForm f = new GamesRevisaoForm();
        f.setProcedente(procede);
        f.setDias(dias);
        return f;
    }

    @BeforeEach
    void setUp() {
        when(autorizacao.exigir(Modulo.GAMES, Acao.LEITURA)).thenReturn(pessoa(1));
        when(autorizacao.exigir(Modulo.REPERTORIO, Acao.LEITURA)).thenReturn(pessoa(1));
        when(autorizacao.exigir(Modulo.GAMES, Acao.ADMIN)).thenReturn(pessoa(9));
        when(autorizacao.exigirAutenticado()).thenReturn(pessoa(2));
        service = new GamesModeracaoServiceImpl(autorizacao, moderacao, usuarios, clock);
    }

    @Test
    void denunciaDaSalaDeJogoExigeGamesEDaVozExigeORepertorioSemGuardarDetalheVazio() {
        existe(2, true);
        service.denunciar(denuncia(2, "SALA_JOGO"));
        service.denunciar(denuncia(2, "SALA_VOZ"));
        verify(autorizacao).exigir(Modulo.GAMES, Acao.LEITURA);
        verify(autorizacao).exigir(Modulo.REPERTORIO, Acao.LEITURA);
        verify(moderacao).denunciar(1L, 2L, "SALA_JOGO", "ABC123", "ASSEDIO", null, AGORA);
        verify(moderacao).denunciar(1L, 2L, "SALA_VOZ", "ABC123", "ASSEDIO", null, AGORA);
    }

    @Test
    void naoDenunciaASiMesmoNemContaInexistenteOuInativa() {
        assertThrows(EntradaInvalidaException.class, () -> service.denunciar(denuncia(1, "SALA_JOGO")));
        existe(3, false);
        assertThrows(NaoEncontradoException.class, () -> service.denunciar(denuncia(3, "SALA_JOGO")));
        when(usuarios.buscarPorId(4L)).thenReturn(Optional.empty());
        assertThrows(NaoEncontradoException.class, () -> service.denunciar(denuncia(4, "SALA_JOGO")));
        verify(moderacao, never()).denunciar(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void filaSoParaAdminComJanelaELimiteDaPrioridadeAutomatica() {
        service.fila();
        verify(autorizacao).exigir(Modulo.GAMES, Acao.ADMIN);
        verify(moderacao).denunciasAbertas(AGORA.minusDays(GamesModeracaoServiceImpl.JANELA_DIAS),
                GamesModeracaoServiceImpl.LIMITE_PRIORIDADE);
        when(autorizacao.exigir(Modulo.GAMES, Acao.ADMIN)).thenThrow(new AcessoNegadoException("Sem acesso."));
        assertThrows(AcessoNegadoException.class, () -> service.fila());
        assertThrows(AcessoNegadoException.class, () -> service.recursos());
        assertThrows(AcessoNegadoException.class, () -> service.revisar(1L, revisao(true, 7)));
        assertThrows(AcessoNegadoException.class, () -> service.revogar(1L));
    }

    @Test
    void denunciaProcedenteBaneOsDiasDecididosPorUmaPessoa() {
        when(moderacao.denunciaAberta(5L)).thenReturn(Optional.of(
                new GamesDenunciaDto(5L, 2L, "SALA_JOGO", "ABC123", "ASSEDIO", null, AGORA, 3, true)));
        when(moderacao.revisar(5L, "PROCEDENTE", 9L, AGORA)).thenReturn(true);
        service.revisar(5L, revisao(true, 7));
        verify(moderacao).banir(2L, AGORA, AGORA.plusDays(7), "ASSEDIO", 5L, 9L);
    }

    @Test
    void improcedenteOuSemDiasNaoBaneERevisaoRepetidaConflita() {
        when(moderacao.denunciaAberta(5L)).thenReturn(Optional.of(
                new GamesDenunciaDto(5L, 2L, "SALA_JOGO", null, "LINGUAGEM", null, AGORA, 1, false)));
        when(moderacao.revisar(anyLong(), anyString(), anyLong(), any())).thenReturn(true);
        service.revisar(5L, revisao(false, 7));
        service.revisar(5L, revisao(true, 0));
        verify(moderacao, never()).banir(any(), any(), any(), any(), any(), any());
        when(moderacao.revisar(anyLong(), anyString(), anyLong(), any())).thenReturn(false);
        assertThrows(ConflitoException.class, () -> service.revisar(5L, revisao(true, 3)));
        when(moderacao.denunciaAberta(6L)).thenReturn(Optional.empty());
        assertThrows(NaoEncontradoException.class, () -> service.revisar(6L, revisao(true, 3)));
    }

    @Test
    void moderadorNaoRevisaDenunciaNemRecursoSobreSiMesmo() {
        when(moderacao.denunciaAberta(5L)).thenReturn(Optional.of(
                new GamesDenunciaDto(5L, 9L, "SALA_VOZ", null, "OUTRO", null, AGORA, 1, false)));
        assertThrows(AcessoNegadoException.class, () -> service.revisar(5L, revisao(true, 7)));
        when(moderacao.recursoAberto(8L)).thenReturn(Optional.of(
                new GamesRecursoDto(8L, 4L, 9L, AGORA.plusDays(3), "OUTRO", "Não fui eu.", AGORA)));
        assertThrows(AcessoNegadoException.class, () -> service.decidirRecurso(8L, new GamesDecisaoRecursoForm()));
        verify(moderacao, never()).revisar(any(), any(), any(), any());
        verify(moderacao, never()).decidirRecurso(any(), any(), any(), any(), any());
    }

    @Test
    void recursoAceitoRevogaOBanimentoENegadoMantem() {
        when(moderacao.recursoAberto(8L)).thenReturn(Optional.of(
                new GamesRecursoDto(8L, 4L, 2L, AGORA.plusDays(3), "ASSEDIO", "Não fui eu.", AGORA)));
        when(moderacao.decidirRecurso(anyLong(), anyString(), any(), anyLong(), any())).thenReturn(true);
        GamesDecisaoRecursoForm negado = new GamesDecisaoRecursoForm();
        negado.setAceito(false);
        service.decidirRecurso(8L, negado);
        verify(moderacao, never()).revogar(any(), any(), any());
        GamesDecisaoRecursoForm aceito = new GamesDecisaoRecursoForm();
        aceito.setAceito(true);
        aceito.setResposta(" Revisto. ");
        service.decidirRecurso(8L, aceito);
        verify(moderacao).decidirRecurso(8L, "ACEITO", "Revisto.", 9L, AGORA);
        verify(moderacao).revogar(4L, 9L, AGORA);
    }

    @Test
    void recursoSoDaPropriaPessoaEUmPorBanimento() {
        when(moderacao.recorrer(4L, 2L, "Não fui eu.", AGORA)).thenReturn(true, false);
        service.recorrer(4L, " Não fui eu. ");
        assertThrows(ConflitoException.class, () -> service.recorrer(4L, "Não fui eu."));
    }

    @Test
    void meuBanimentoMostraSoOVigenteDeQuemPergunta() {
        GamesBanimentoDto b = new GamesBanimentoDto(4L, 2L, AGORA.minusDays(1), AGORA.plusDays(6), "ASSEDIO");
        when(moderacao.banimentoVigente(2L, AGORA)).thenReturn(Optional.of(b), Optional.empty());
        assertEquals(b, service.meuBanimento());
        assertNull(service.meuBanimento());
    }

    @Test
    void revogarSemBanimentoVigenteNaoEncontra() {
        when(moderacao.revogar(4L, 9L, AGORA)).thenReturn(true, false);
        service.revogar(4L);
        assertThrows(NaoEncontradoException.class, () -> service.revogar(4L));
    }
}
