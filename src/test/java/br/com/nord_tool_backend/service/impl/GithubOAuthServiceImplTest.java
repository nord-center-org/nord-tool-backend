package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.GithubOAuthService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GithubOAuthServiceImplTest {
    private static final Instant INICIO = Instant.parse("2026-12-09T19:00:00Z");
    private static final String CALLBACK = "https://api.nord.test/api/v1/nord-tool/central-equipe/entregas/github/callback";
    private static final String HOME = "https://front.nord.test/central-equipe";
    private final AtomicReference<Instant> agora = new AtomicReference<>(INICIO);
    private final AtomicReference<UsuarioAutenticado> conta = new AtomicReference<>(principal(42, INICIO));
    private final Clock clock = new Clock() {
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return agora.get(); }
    };
    private final RestTemplate http = new RestTemplate();
    private final MockRestServiceServer servidor = MockRestServiceServer.bindTo(http).build();
    private final GithubOAuthServiceImpl oauth = new GithubOAuthServiceImpl(() -> Optional.ofNullable(conta.get()),
            mock(AutorizacaoService.class), http, clock, "Iv1.teste", "prova-sintetica", CALLBACK, HOME, "conta-dono", 42);

    private static UsuarioAutenticado principal(long id, Instant login) {
        return new UsuarioAutenticado(id, null, "ADMIN", Map.of(), 0, login);
    }

    private void negociar(String login, int expira) {
        servidor.expect(requestTo("https://github.com/login/oauth/access_token")).andExpect(method(HttpMethod.POST))
                .andExpect(content().string(allOf(containsString("code=prova"), containsString("code_verifier="))))
                .andRespond(withSuccess("{\"token_type\":\"bearer\",\"access_token\":\"ghu_teste\",\"expires_in\":" + expira + "}", MediaType.APPLICATION_JSON));
        servidor.expect(requestTo("https://api.github.com/user")).andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer ghu_teste"))
                .andRespond(withSuccess("{\"login\":\"" + login + "\"}", MediaType.APPLICATION_JSON));
    }

    @Test
    void linkOficialComPkceEEstadoAleatorio() {
        GithubOAuthService.Inicio i = oauth.iniciar();
        var url = UriComponentsBuilder.fromUriString(i.getUrl()).build();
        assertEquals("github.com", url.getHost());
        assertEquals("S256", url.getQueryParams().getFirst("code_challenge_method"));
        assertEquals(43, url.getQueryParams().getFirst("code_challenge").length());
        assertEquals(i.getState(), url.getQueryParams().getFirst("state"));
        assertNotEquals(i.getState(), oauth.iniciar().getState());
        assertFalse(i.getUrl().contains("prova-sintetica"));
        assertFalse(oauth.conexaoAtual().isPresent());
    }

    @Test
    void callbackSoGuardaCodigoEConfirmacaoExigeSessaoOriginalComUsoUnico() {
        negociar("conta-dono", 100);
        String s = oauth.iniciar().getState();
        assertEquals(URI.create(HOME + "?aba=entregas&github_retorno=" + s), oauth.receber(s, "prova", null));
        assertFalse(oauth.conexaoAtual().isPresent());
        conta.set(principal(42, INICIO.plusSeconds(1)));
        assertThrows(ConflitoException.class, () -> oauth.confirmar(s));
        conta.set(principal(43, INICIO));
        assertThrows(AcessoNegadoException.class, () -> oauth.confirmar(s));
        conta.set(principal(42, INICIO));
        assertEquals("conta-dono", oauth.confirmar(s));
        assertTrue(oauth.conexaoAtual().isPresent());
        assertThrows(ConflitoException.class, () -> oauth.confirmar(s));
        conta.set(principal(42, INICIO.plusSeconds(1)));
        assertFalse(oauth.conexaoAtual().isPresent());
        conta.set(principal(42, INICIO));
        oauth.desconectar();
        assertFalse(oauth.conexaoAtual().isPresent());
        servidor.verify();
    }

    @Test
    void estadoAntigoEDesconhecidoNuncaTrocamCodigo() {
        String s = oauth.iniciar().getState();
        assertEquals(URI.create(HOME + "?aba=entregas&github=erro"), oauth.receber("inválido", "prova", null));
        agora.set(INICIO.plusSeconds(601));
        assertEquals(URI.create(HOME + "?aba=entregas&github=erro"), oauth.receber(s, "prova", null));
        assertThrows(ConflitoException.class, () -> oauth.confirmar(s));
        servidor.verify();
    }

    @Test
    void rejeitaContaGithubQueNaoCorrespondeAoLoginAutorizado() {
        negociar("outra-conta", 100);
        String s = oauth.iniciar().getState();
        oauth.receber(s, "prova", null);
        assertThrows(AcessoNegadoException.class, () -> oauth.confirmar(s));
        assertFalse(oauth.conexaoAtual().isPresent());
        servidor.verify();
    }

    @Test
    void tokenExpiradoNaoFicaDisponivel() {
        negociar("conta-dono", 5);
        String s = oauth.iniciar().getState();
        oauth.receber(s, "prova", null);
        oauth.confirmar(s);
        agora.set(INICIO.plusSeconds(5));
        assertFalse(oauth.conexaoAtual().isPresent());
        servidor.verify();
    }
}
