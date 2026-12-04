package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.LugiaOrquestracaoService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LugiaOrquestracaoServiceImplTest {
    @TempDir Path pasta;
    private final AutorizacaoService auth = mock(AutorizacaoService.class);
    private final UsuarioAutenticado user = mock(UsuarioAutenticado.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-04T19:00:00Z"), ZoneOffset.UTC);
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private LugiaOrquestracaoService servico;

    @BeforeEach void iniciar() {
        when(auth.exigir(Modulo.LUGIA, Acao.ADMIN)).thenReturn(user);
        when(user.getId()).thenReturn(17L);
        servico = iniciar(clock);
    }

    private LugiaOrquestracaoService iniciar(Clock c) {
        return new LugiaOrquestracaoServiceImpl(pasta.toString(), json, auth, c);
    }

    @Test void aprovaDistribuiEConsolidaQuatroEtapasComPersistencia() throws Exception {
        assertTrue(servico.listar().isEmpty());
        List<String> ai = List.of("codex","claude","gemini","opencode");
        String id = servico.criar("Revise o fluxo do Estúdio", ai).getId();
        assertNull(servico.reservar("codex"));
        assertTrue(servico.aprovar(id).isAprovado());
        servico = iniciar(clock);
        for (String provedor : ai) {
            var trabalho = servico.reservar(provedor);
            assertEquals(id, trabalho.getId());
            assertNull(servico.reservar(provedor));
            assertThrows(EntradaInvalidaException.class, () -> servico.concluir(id, provedor,
                    "00000000-0000-0000-0000-000000000001", "CONCLUIDA", "errado"));
            servico.concluir(id, provedor, trabalho.getReserva(), "CONCLUIDA", "Resposta em análise");
        }
        var p = servico.listar().get(0);
        assertEquals(4, p.getEtapas().size());
        assertTrue(p.getEtapas().stream().allMatch(e -> "CONCLUIDA".equals(e.getEstado())));
        assertFalse(json.writeValueAsString(p).contains("segredo"));
    }

    @Test void isolamentoDoDonoCancelamentoEValidadeDaReserva() throws Exception {
        String id = servico.criar("Revise só este fluxo", List.of("codex","claude")).getId();
        servico.aprovar(id);
        var job = servico.reservar("codex");
        when(user.getId()).thenReturn(18L);
        assertTrue(servico.listar().isEmpty());
        assertThrows(NaoEncontradoException.class, () -> servico.aprovar(id));
        when(user.getId()).thenReturn(17L);
        assertTrue(servico.cancelar(id).isCancelado());
        assertNull(servico.reservar("claude"));
        assertThrows(EntradaInvalidaException.class, () -> servico.aprovar(id));
        servico = iniciar(Clock.offset(clock, Duration.ofMinutes(13)));
        assertEquals("INDETERMINADA", servico.listar().get(0).getEtapas().get(0).getEstado());
        assertThrows(EntradaInvalidaException.class, () -> servico.concluir(id, "codex", job.getReserva(), "CONCLUIDA", "atrasado"));
        assertNull(servico.reservar("codex"));
    }

    @Test void recusaCamposInvalidosEControlaVolume() throws Exception {
        assertThrows(EntradaInvalidaException.class, () -> servico.criar("", List.of("codex")));
        assertThrows(EntradaInvalidaException.class, () -> servico.criar("Análise", List.of("shell")));
        assertThrows(EntradaInvalidaException.class, () -> servico.reservar("shell"));
        assertThrows(NaoEncontradoException.class, () -> servico.aprovar("../../fora"));
        for (int i = 0; i < 12; i++) servico.criar("Análise "+i, List.of("codex"));
        assertThrows(EntradaInvalidaException.class, () -> servico.criar("Fila cheia", List.of("codex")));
    }
}
