package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.Usuario;
import br.com.nord_tool_backend.dto.ExclusaoContaDto;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.SolicitarExclusaoForm;
import br.com.nord_tool_backend.repository.SolicitacaoExclusaoRepository;
import br.com.nord_tool_backend.repository.SolicitacaoExclusaoRepository.Solicitacao;
import br.com.nord_tool_backend.repository.SolicitacaoExclusaoRepository.Vencida;
import br.com.nord_tool_backend.repository.UsuarioRepository;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AcessoService;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.EmailService;
import br.com.nord_tool_backend.service.LimiteTentativasService;
import br.com.nord_tool_backend.service.SessaoService;
import br.com.nord_tool_backend.service.ModeloEmailService.Modelo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ExclusaoContaServiceImplTest {

    private static final Clock RELOGIO = Clock.fixed(Instant.parse("2026-12-18T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 18, 12, 0);

    private SolicitacaoExclusaoRepository repository;
    private UsuarioRepository usuarios;
    private AcessoService acessos;
    private PasswordEncoder encoder;
    private LimiteTentativasService limite;
    private EmailService email;
    private SessaoService sessoes;
    private ExclusaoContaServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(SolicitacaoExclusaoRepository.class);
        usuarios = mock(UsuarioRepository.class);
        acessos = mock(AcessoService.class);
        encoder = mock(PasswordEncoder.class);
        limite = mock(LimiteTentativasService.class);
        email = mock(EmailService.class);
        sessoes = mock(SessaoService.class);
        AutorizacaoService autorizacao = mock(AutorizacaoService.class);
        when(autorizacao.exigirAutenticado()).thenReturn(new UsuarioAutenticado(7L, "a@b.com", "BASICO", Map.of(), 0, Instant.now()));
        service = new ExclusaoContaServiceImpl(repository, usuarios, autorizacao, acessos, encoder, limite, email, sessoes, RELOGIO);
        Usuario u = new Usuario();
        u.setNmEmail("a@b.com");
        u.setNmNome("Ana");
        u.setNmSenhaHash("hash");
        when(usuarios.buscarPorId(7L)).thenReturn(Optional.of(u));
        when(encoder.matches("certa", "hash")).thenReturn(true);
        when(repository.buscarAberta(7L)).thenReturn(Optional.empty());
        when(acessos.administradoresAtivos()).thenReturn(Set.of(1L, 7L));
    }

    private static SolicitarExclusaoForm form(String senha) {
        SolicitarExclusaoForm f = new SolicitarExclusaoForm();
        f.setSenha(senha);
        return f;
    }

    @Test
    void situacaoSemPedido() {
        ExclusaoContaDto dto = service.situacao();
        assertFalse(dto.pendente());
    }

    @Test
    void situacaoComPedidoMostraDatas() {
        when(repository.buscarAberta(7L)).thenReturn(Optional.of(new Solicitacao(3L, AGORA, AGORA.plusDays(15))));
        ExclusaoContaDto dto = service.situacao();
        assertTrue(dto.pendente());
        assertEquals("18/12/2026 às 12:00", dto.pedidoEm());
        assertEquals("02/01/2027 às 12:00", dto.cancelavelAte());
    }

    @Test
    void solicitarGravaQuinzeDiasEAvisaPorEmail() {
        ExclusaoContaDto dto = service.solicitar(form("certa"));
        verify(limite).registrar("exclusao-usuario:7", 5);
        verify(repository).inserir(7L, AGORA, AGORA.plusDays(15));
        verify(email).enfileirar("a@b.com", Modelo.EXCLUSAO_PEDIDA, Map.of("nome", "Ana", "ate", "02/01/2027 às 12:00"));
        assertTrue(dto.pendente());
        assertEquals("02/01/2027 às 12:00", dto.cancelavelAte());
    }

    @Test
    void servidorEmUtcMostraHorarioDeBrasilia() {
        AutorizacaoService autorizacao = mock(AutorizacaoService.class);
        when(autorizacao.exigirAutenticado()).thenReturn(new UsuarioAutenticado(7L, "a@b.com", "BASICO", Map.of(), 0, Instant.now()));
        Clock utc = Clock.fixed(Instant.parse("2026-12-18T15:00:00Z"), ZoneId.of("UTC"));
        ExclusaoContaServiceImpl emUtc = new ExclusaoContaServiceImpl(repository, usuarios, autorizacao, acessos, encoder, limite, email, sessoes, utc);
        LocalDateTime agoraUtc = LocalDateTime.of(2026, 12, 18, 15, 0);

        ExclusaoContaDto dto = emUtc.solicitar(form("certa"));

        verify(repository).inserir(7L, agoraUtc, agoraUtc.plusDays(15));
        verify(email).enfileirar("a@b.com", Modelo.EXCLUSAO_PEDIDA, Map.of("nome", "Ana", "ate", "02/01/2027 às 12:00"));
        assertEquals("18/12/2026 às 12:00", dto.pedidoEm());
        assertEquals("02/01/2027 às 12:00", dto.cancelavelAte());
    }

    @Test
    void senhaErradaNaoGrava() {
        assertThrows(EntradaInvalidaException.class, () -> service.solicitar(form("errada")));
        verify(repository, never()).inserir(any(), any(), any());
    }

    @Test
    void usuarioInexistente() {
        when(usuarios.buscarPorId(7L)).thenReturn(Optional.empty());
        assertThrows(NaoEncontradoException.class, () -> service.solicitar(form("certa")));
    }

    @Test
    void pedidoJaAbertoDaConflito() {
        when(repository.buscarAberta(7L)).thenReturn(Optional.of(new Solicitacao(3L, AGORA, AGORA.plusDays(15))));
        ConflitoException e = assertThrows(ConflitoException.class, () -> service.solicitar(form("certa")));
        assertEquals(ExclusaoContaServiceImpl.CD_JA_PEDIDA, e.getCdErro());
        verify(repository, never()).inserir(any(), any(), any());
    }

    @Test
    void ultimoAdminNaoPodePedir() {
        when(acessos.administradoresAtivos()).thenReturn(Set.of(7L));
        NegocioException e = assertThrows(NegocioException.class, () -> service.solicitar(form("certa")));
        assertEquals(ExclusaoContaServiceImpl.CD_ULTIMO_ADMIN, e.getCdErro());
        verify(repository, never()).inserir(any(), any(), any());
    }

    @Test
    void quemNaoEAdminPodePedirMesmoComUmSoAdmin() {
        when(acessos.administradoresAtivos()).thenReturn(Set.of(1L));
        service.solicitar(form("certa"));
        verify(repository).inserir(7L, AGORA, AGORA.plusDays(15));
    }

    @Test
    void cancelarPedidoAberto() {
        when(repository.buscarAberta(7L)).thenReturn(Optional.of(new Solicitacao(3L, AGORA, AGORA.plusDays(15))));
        when(repository.cancelar(3L, AGORA)).thenReturn(true);
        assertFalse(service.cancelar().pendente());
        verify(email).enfileirar("a@b.com", Modelo.EXCLUSAO_CANCELADA, Map.of("nome", "Ana"));
    }

    @Test
    void cancelarSemPedido() {
        assertThrows(NaoEncontradoException.class, () -> service.cancelar());
    }

    @Test
    void cancelarQueJaFoiExecutadoNoMeioDoCaminho() {
        when(repository.buscarAberta(7L)).thenReturn(Optional.of(new Solicitacao(3L, AGORA, AGORA.plusDays(15))));
        when(repository.cancelar(3L, AGORA)).thenReturn(false);
        assertThrows(NaoEncontradoException.class, () -> service.cancelar());
        verify(email, never()).enfileirar(any(), any(), any());
    }

    @Test
    void jobExecutaVencidoInvalidaSessaoEAvisa() {
        when(repository.vencidas(AGORA)).thenReturn(List.of(new Vencida(3L, 7L, AGORA.minusMinutes(1))));
        when(encoder.encode(anyString())).thenReturn("descartavel");
        when(repository.executar(3L, 7L, "descartavel", AGORA)).thenReturn(4);
        assertEquals(1, service.executarVencidos());
        verify(sessoes).invalidar(7L);
        verify(email).enviar("a@b.com", Modelo.CONTA_EXCLUIDA, Map.of());
    }

    @Test
    void jobPulaQuemVirouUnicaAdministradora() {
        when(repository.vencidas(AGORA)).thenReturn(List.of(new Vencida(3L, 7L, AGORA)));
        when(acessos.administradoresAtivos()).thenReturn(Set.of(7L));
        assertEquals(0, service.executarVencidos());
        verify(repository, never()).executar(anyLong(), anyLong(), any(), any());
    }

    @Test
    void jobIgnoraPedidoCanceladoNoMeioDoCaminho() {
        when(repository.vencidas(AGORA)).thenReturn(List.of(new Vencida(3L, 7L, AGORA)));
        when(encoder.encode(anyString())).thenReturn("h");
        when(repository.executar(3L, 7L, "h", AGORA)).thenReturn(-1);
        assertEquals(0, service.executarVencidos());
        verify(sessoes, never()).invalidar(anyLong());
        verify(email, never()).enviar(any(), any(), any());
    }

    @Test
    void falhaDeUmaPessoaNaoParaAsOutras() {
        when(repository.vencidas(AGORA)).thenReturn(List.of(new Vencida(3L, 7L, AGORA), new Vencida(4L, 8L, AGORA)));
        when(encoder.encode(anyString())).thenReturn("h");
        when(repository.executar(3L, 7L, "h", AGORA)).thenThrow(new IllegalStateException("fk"));
        when(repository.executar(4L, 8L, "h", AGORA)).thenReturn(0);
        when(usuarios.buscarPorId(8L)).thenReturn(Optional.empty());
        assertEquals(1, service.executarVencidos());
        verify(sessoes).invalidar(8L);
        verify(email, never()).enviar(any(), any(), any());
    }
}
