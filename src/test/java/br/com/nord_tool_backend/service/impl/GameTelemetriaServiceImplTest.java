package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.LimiteRequisicoesException;
import br.com.nord_tool_backend.exception.NaoAutenticadoException;
import br.com.nord_tool_backend.form.GameTelemetriaForm;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GameTelemetriaServiceImplTest {
    private final AutorizacaoService auth = mock(AutorizacaoService.class);
    private final GameTelemetriaServiceImpl service = new GameTelemetriaServiceImpl(auth, Clock.systemUTC());
    private UsuarioAutenticado usuario(long id, Acao acao) {
        return new UsuarioAutenticado(id, "", "", Map.of(Modulo.GAMES, acao), 0, Instant.EPOCH);
    }
    private GameTelemetriaForm form(UUID id, Boolean consentimento) {
        return new GameTelemetriaForm(id, consentimento, "kart", "celular", 60, 30, 200, 1, 0);
    }

    @Test void requerPermissaoAntesDeLerOuReceber() {
        when(auth.exigir(Modulo.GAMES, Acao.LEITURA)).thenThrow(new NaoAutenticadoException("Autenticação necessária"));
        assertThrows(NaoAutenticadoException.class, () -> service.receber(form(UUID.randomUUID(), true)));
        when(auth.exigir(Modulo.GAMES, Acao.ADMIN)).thenThrow(new AcessoNegadoException("Sem permissão"));
        assertThrows(AcessoNegadoException.class, service::painel);
    }

    @Test void exigeConsentimentoDadosEIdAutenticado() {
        when(auth.exigir(Modulo.GAMES, Acao.LEITURA)).thenReturn(usuario(1, Acao.LEITURA));
        assertThrows(EntradaInvalidaException.class, () -> service.receber(form(UUID.randomUUID(), false)));
        assertThrows(EntradaInvalidaException.class, () -> service.receber(form(UUID.randomUUID(), null)));
        assertThrows(EntradaInvalidaException.class, () -> service.receber(null));
        assertThrows(EntradaInvalidaException.class, () -> service.receber(
                new GameTelemetriaForm(UUID.randomUUID(), true, "kart", "celular", 60, 30, 200, null, 0)));
    }

    @Test void cotaEIdempotenciaSemVazarRelato() {
        when(auth.exigir(Modulo.GAMES, Acao.LEITURA)).thenReturn(usuario(1, Acao.LEITURA));
        when(auth.exigir(Modulo.GAMES, Acao.ADMIN)).thenReturn(usuario(9, Acao.ADMIN));
        UUID id = UUID.randomUUID();
        service.receber(form(id, true));
        service.receber(form(id, true));
        service.receber(form(UUID.randomUUID(), true));
        service.receber(form(UUID.randomUUID(), true));
        assertThrows(LimiteRequisicoesException.class, () -> service.receber(form(UUID.randomUUID(), true)));
        assertTrue(service.painel().isEmpty());
        for (int conta = 2; conta <= 5; conta++) {
            when(auth.exigir(Modulo.GAMES, Acao.LEITURA)).thenReturn(usuario(conta, Acao.LEITURA));
            service.receber(form(UUID.randomUUID(), true));
        }
        var linha = service.painel().getFirst();
        assertEquals("kart", linha.jogo());
        assertEquals("celular", linha.tela());
        assertEquals(7, linha.relatos());
        assertEquals(60, linha.mediaFpsMedianas());
        assertEquals(7, linha.partidas());
    }
}
