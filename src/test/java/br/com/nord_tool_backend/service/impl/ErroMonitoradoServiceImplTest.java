package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.service.erros.ColetorErrosProvider;
import io.sentry.JsonSerializer;
import io.sentry.SentryEvent;
import io.sentry.SentryOptions;
import io.sentry.protocol.SentryException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.MDC;

import java.io.StringWriter;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** SPEC-06 E03 (D2): o evento sai por allowlist, sem dados pessoais, e 4xx não gera evento. */
class ErroMonitoradoServiceImplTest {

    private static final String EMAIL_CANARIO = "canario.ficticio@exemplo.invalid";
    private static final String TOKEN_CANARIO = "Bearer tokencanario123";
    private static final String CORPO_CANARIO = "{\"senha\":\"senhacanaria\"}";
    // Longo o bastante para não coincidir por acaso com o id, o horário ou os números do próprio evento.
    private static final String ID_CANARIO = "987654321987";

    private final ColetorErrosProvider coletor = mock(ColetorErrosProvider.class);
    private final ErroMonitoradoServiceImpl service = new ErroMonitoradoServiceImpl(coletor, "abc123");

    @BeforeEach
    void setUp() {
        when(coletor.ativo()).thenReturn(true);
        MDC.put(ApiResponseBody.MDC_ID_CORRELACAO, "corr-1234-abcd");
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    private static RuntimeException erroComDadosPessoais() {
        IllegalStateException causa = new IllegalStateException("token " + TOKEN_CANARIO + " corpo " + CORPO_CANARIO);
        return new RuntimeException("usuário " + EMAIL_CANARIO + " na obra " + ID_CANARIO, causa);
    }

    private SentryEvent enviado() {
        ArgumentCaptor<SentryEvent> captor = ArgumentCaptor.forClass(SentryEvent.class);
        verify(coletor).enviar(captor.capture());
        return captor.getValue();
    }

    private static String json(SentryEvent evento) throws Exception {
        StringWriter saida = new StringWriter();
        new JsonSerializer(new SentryOptions()).serialize(evento, saida);
        return saida.toString();
    }

    @Test
    void erro500VaiComRotaVersaoECorrelacao() {
        service.registrar(erroComDadosPessoais(), 500, "GET", "/api/v1/nord-tool/obras/{id}");

        SentryEvent evento = enviado();
        assertEquals("abc123", evento.getRelease());
        assertEquals("GET /api/v1/nord-tool/obras/{id}", evento.getTransaction());
        assertEquals("/api/v1/nord-tool/obras/{id}", evento.getTag("rota"));
        assertEquals("GET", evento.getTag("metodo"));
        assertEquals("corr-1234-abcd", evento.getTag("idCorrelacao"));
        List<SentryException> excecoes = evento.getExceptions();
        assertEquals(2, excecoes.size());
        assertEquals("IllegalStateException", excecoes.get(0).getType());
        assertEquals("RuntimeException", excecoes.get(1).getType());
        assertNull(excecoes.get(1).getValue());
        assertFalse(excecoes.get(1).getStacktrace().getFrames().isEmpty());
    }

    @Test
    void eventoSerializadoNaoLevaDadosPessoais() throws Exception {
        service.registrar(erroComDadosPessoais(), 500, "POST", "/api/v1/nord-tool/obras/{id}");

        String payload = json(enviado());
        for (String canario : new String[] {EMAIL_CANARIO, "tokencanario123", "senhacanaria", ID_CANARIO, "Bearer"}) {
            assertFalse(payload.contains(canario), "o evento levou " + canario);
        }
        assertFalse(payload.contains("\"user\""));
        assertFalse(payload.contains("\"request\""));
        assertFalse(payload.contains("\"breadcrumbs\""));
    }

    @Test
    void semRotaUsaDesconhecida() {
        service.registrar(new RuntimeException(), 503, "GET", null);

        assertEquals(ErroMonitoradoServiceImpl.ROTA_DESCONHECIDA, enviado().getTag("rota"));
    }

    @Test
    void semCorrelacaoNaoInventaUma() {
        MDC.clear();
        service.registrar(new RuntimeException(), 500, null, " ");

        SentryEvent evento = enviado();
        assertNull(evento.getTag("idCorrelacao"));
        assertEquals(ErroMonitoradoServiceImpl.ROTA_DESCONHECIDA, evento.getTransaction());
    }

    @Test
    void erro4xxNaoGeraEvento() {
        for (int status : new int[] {400, 401, 403, 404, 409, 429}) {
            service.registrar(new RuntimeException(), status, "GET", "/x");
        }
        verify(coletor, never()).enviar(any());
    }

    @Test
    void semDsnNadaEEnviado() {
        when(coletor.ativo()).thenReturn(false);
        service.registrar(new RuntimeException(), 500, "GET", "/x");
        verify(coletor, never()).enviar(any());
    }

    @Test
    void erroNuloNaoGeraEvento() {
        service.registrar(null, 500, "GET", "/x");
        verify(coletor, never()).enviar(any());
    }

    @Test
    void falhaNoEnvioNaoPropaga() {
        doThrow(new IllegalStateException("fora do ar")).when(coletor).enviar(any());
        service.registrar(new RuntimeException(), 500, "GET", "/x");
        verify(coletor).enviar(any());
    }

    @Test
    void framesDaAplicacaoMarcadosComoInApp() {
        RuntimeException erro = new RuntimeException();
        erro.setStackTrace(new StackTraceElement[] {
                new StackTraceElement("br.com.nord_tool_backend.service.impl.ObraServiceImpl", "buscar", "ObraServiceImpl.java", 42),
                new StackTraceElement("org.springframework.Algo", "chamar", null, -1)});
        service.registrar(erro, 500, "GET", "/x");

        var frames = enviado().getExceptions().get(0).getStacktrace().getFrames();
        assertEquals(2, frames.size());
        assertFalse(frames.get(0).isInApp());
        assertNull(frames.get(0).getLineno());
        assertTrue(frames.get(1).isInApp());
        assertEquals(42, frames.get(1).getLineno());
    }
}
