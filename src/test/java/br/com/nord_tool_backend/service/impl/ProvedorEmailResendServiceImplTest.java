package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.service.ProvedorEmailService.ResultadoEnvio;
import br.com.nord_tool_backend.service.ProvedorEmailService.Situacao;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProvedorEmailResendServiceImplTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private HttpServer servidor;
    private final AtomicInteger status = new AtomicInteger(200);
    private final AtomicInteger atraso = new AtomicInteger(0);
    private final AtomicReference<String> corpo = new AtomicReference<>();
    private final AtomicReference<String> autorizacao = new AtomicReference<>();
    private String url;

    @BeforeEach
    void iniciar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/emails", troca -> {
            corpo.set(new String(troca.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            autorizacao.set(troca.getRequestHeaders().getFirst("Authorization"));
            try {
                Thread.sleep(atraso.get());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] resposta = "{\"id\":\"x\"}".getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(status.get(), resposta.length);
            troca.getResponseBody().write(resposta);
            troca.close();
        });
        servidor.start();
        url = "http://127.0.0.1:" + servidor.getAddress().getPort() + "/";
    }

    @AfterEach
    void parar() {
        servidor.stop(0);
    }

    private ProvedorEmailResendServiceImpl provedor(String chave, String remetente) {
        return new ProvedorEmailResendServiceImpl(mapper, url, chave, remetente);
    }

    @Test
    void enviaPelaApiComChaveRemetenteHtmlELogo() {
        ResultadoEnvio r = provedor("re_teste", "contato@nordtool.app")
                .enviar("ana@exemplo.com", "Assunto", "texto", "<p>html</p>");

        assertThat(r.enviado()).isTrue();
        assertThat(autorizacao.get()).isEqualTo("Bearer re_teste");
        JsonNode json = mapper.readTree(corpo.get());
        assertThat(json.get("from").asText()).isEqualTo("NordTool <contato@nordtool.app>");
        assertThat(json.get("to").get(0).asText()).isEqualTo("ana@exemplo.com");
        assertThat(json.get("subject").asText()).isEqualTo("Assunto");
        assertThat(json.get("text").asText()).isEqualTo("texto");
        assertThat(json.get("html").asText()).isEqualTo("<p>html</p>");
        JsonNode anexo = json.get("attachments").get(0);
        assertThat(anexo.get("content_id").asText()).isEqualTo("logo");
        assertThat(anexo.get("content").asText()).isNotBlank();
    }

    @Test
    void semHtmlMandaSoTextoESemAnexo() {
        assertThat(provedor("re_teste", "contato@nordtool.app").enviar("a@b.com", "A", "t", null).enviado()).isTrue();
        JsonNode json = mapper.readTree(corpo.get());
        assertThat(json.has("html")).isFalse();
        assertThat(json.has("attachments")).isFalse();
    }

    @Test
    void enderecoRecusadoEhFalhaDefinitiva() {
        status.set(422);
        ResultadoEnvio r = provedor("re_teste", "c@n.app").enviar("x", "A", "t", null);
        assertThat(r.situacao()).isEqualTo(Situacao.FALHA_DEFINITIVA);
        assertThat(r.erro()).isEqualTo("Http422");
        status.set(400);
        assertThat(provedor("re_teste", "c@n.app").enviar("x", "A", "t", null).situacao())
                .isEqualTo(Situacao.FALHA_DEFINITIVA);
    }

    @Test
    void cotaServidorOuChaveErradaSaoTemporarias() {
        for (int s : new int[]{429, 500, 503, 401, 403}) {
            status.set(s);
            ResultadoEnvio r = provedor("re_teste", "c@n.app").enviar("a@b.com", "A", "t", null);
            assertThat(r.situacao()).as("status " + s).isEqualTo(Situacao.FALHA_TEMPORARIA);
            assertThat(r.erro()).isEqualTo("Http" + s);
        }
    }

    @Test
    void timeoutEhFalhaTemporaria() throws Exception {
        atraso.set(1500);
        HttpClient cliente = mock(HttpClient.class);
        HttpClient real = HttpClient.newHttpClient();
        when(cliente.send(any(HttpRequest.class), any())).thenAnswer(inv -> {
            HttpRequest original = inv.getArgument(0);
            HttpRequest curta = HttpRequest.newBuilder(original, (n, v) -> true).timeout(Duration.ofMillis(200)).build();
            return real.send(curta, HttpResponse.BodyHandlers.discarding());
        });
        ResultadoEnvio r = new ProvedorEmailResendServiceImpl(cliente, mapper, url, "re_teste", "c@n.app")
                .enviar("a@b.com", "A", "t", null);
        assertThat(r.situacao()).isEqualTo(Situacao.FALHA_TEMPORARIA);
        assertThat(r.erro()).isEqualTo("HttpTimeoutException");
        assertThat(ProvedorEmailResendServiceImpl.TIMEOUT).isLessThanOrEqualTo(Duration.ofSeconds(10));
    }

    @Test
    void servidorForaDoArEhFalhaTemporaria() {
        servidor.stop(0);
        ResultadoEnvio r = provedor("re_teste", "c@n.app").enviar("a@b.com", "A", "t", null);
        assertThat(r.situacao()).isEqualTo(Situacao.FALHA_TEMPORARIA);
    }

    @Test
    void interrupcaoEhTemporariaEPreservaOSinal() throws Exception {
        HttpClient cliente = mock(HttpClient.class);
        when(cliente.send(any(HttpRequest.class), any())).thenThrow(new InterruptedException());
        ResultadoEnvio r = new ProvedorEmailResendServiceImpl(cliente, mapper, url, "re_teste", "c@n.app")
                .enviar("a@b.com", "A", "t", null);
        assertThat(r.situacao()).isEqualTo(Situacao.FALHA_TEMPORARIA);
        assertThat(Thread.interrupted()).isTrue();
    }

    @Test
    void semChaveOuRemetenteNaoEstaConfiguradoENaoChamaAApi() {
        assertThat(provedor("", "c@n.app").configurado()).isFalse();
        assertThat(provedor(" re_teste ", "").configurado()).isFalse();
        assertThat(new ProvedorEmailResendServiceImpl(mapper, "", "re", "c@n.app").configurado()).isFalse();
        assertThat(new ProvedorEmailResendServiceImpl(mapper, null, null, null).configurado()).isFalse();
        assertThat(provedor(null, "c@n.app").enviar("a@b.com", "A", "t", null).situacao())
                .isEqualTo(Situacao.NAO_CONFIGURADO);
        assertThat(corpo.get()).isNull();
        assertThat(provedor("re_teste", "c@n.app").configurado()).isTrue();
    }
}
