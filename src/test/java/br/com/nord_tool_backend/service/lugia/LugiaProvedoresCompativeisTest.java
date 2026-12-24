package br.com.nord_tool_backend.service.lugia;

import br.com.nord_tool_backend.dto.LugiaMensagemDto;
import br.com.nord_tool_backend.dto.LugiaParteDto;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** SPEC-10 E02: provedor compatível só por configuração e lista fechada de endpoints do OpenRouter. Dados fictícios. */
class LugiaProvedoresCompativeisTest {

    private final ObjectMapper json = new ObjectMapper();
    private HttpServer servidor;

    @AfterEach
    void parar() {
        if (servidor != null) servidor.stop(0);
    }

    private static final String UM = "[{\"id\":\"exemplo\",\"nome\":\"Exemplo IA\",\"baseUrl\":\"https://api.exemplo.test/v1/\","
            + "\"chave\":\"LUGIA_CHAVE_EXEMPLO\",\"modelos\":[\"modelo-a\",\" \",\"modelo-b\"],\"gratuito\":true,\"sede\":\"EUA\"}]";

    @Test
    void itemDaListaViraProvedorSemClasseNova() {
        LugiaProvedoresCompativeis registro = new LugiaProvedoresCompativeis(UM, v -> "LUGIA_CHAVE_EXEMPLO".equals(v) ? "sk-teste" : "", json);
        LugiaProvedorCompativel p = registro.provedores().get(0);
        assertEquals("exemplo", p.id());
        assertEquals("Exemplo IA", p.nome());
        assertEquals(List.of("modelo-a", "modelo-b"), p.modelos());
        assertEquals("https://api.exemplo.test/v1/chat/completions", p.url());
        assertTrue(p.disponivel());
        assertTrue(p.gratuito());
        assertFalse(p.leAnexos());
        assertEquals("EUA", p.sede());
    }

    @Test
    void semChaveNoAmbienteFicaIndisponivelEListaVaziaNaoCriaNada() {
        assertFalse(new LugiaProvedoresCompativeis(UM, v -> "", json).provedores().get(0).disponivel());
        assertTrue(new LugiaProvedoresCompativeis("", v -> "", json).provedores().isEmpty());
        assertTrue(new LugiaProvedoresCompativeis(null, v -> "", json).provedores().isEmpty());
    }

    @Test
    void configuracaoInvalidaDerrubaAPartidaDizendoItemECampo() {
        assertErro("item 1 (groq), campo id", UM.replace("\"exemplo\"", "\"groq\""));
        assertErro("item 2 (exemplo), campo id: repetido", "[" + UM.substring(1, UM.length() - 1) + "," + UM.substring(1));
        assertErro("campo baseUrl", UM.replace("https://api.exemplo.test", "http://api.exemplo.test"));
        assertErro("campo baseUrl", UM.replace("https://api.exemplo.test", "https://usuario@api.exemplo.test"));
        assertErro("campo chave", UM.replace("LUGIA_CHAVE_EXEMPLO", "ANTHROPIC_API_KEY"));
        assertErro("campo modelos", UM.replace("[\"modelo-a\",\" \",\"modelo-b\"]", "[]"));
        assertErro("campo nome", UM.replace("\"Exemplo IA\"", "\"\""));
        assertErro("não é um JSON válido", "[{");
        assertErro("precisa ser uma lista", "{}");
    }

    private void assertErro(String trecho, String configuracao) {
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> new LugiaProvedoresCompativeis(configuracao, v -> "", json));
        assertTrue(e.getMessage().contains(trecho), e.getMessage());
        assertFalse(e.getMessage().contains("sk-"), "a mensagem não leva chave");
    }

    @Test
    void conversaEmStreamingComServidorFalsoERepeteNo429() throws Exception {
        AtomicInteger pedidos = new AtomicInteger();
        List<String> corpos = Collections.synchronizedList(new ArrayList<>());
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/v1/chat/completions", troca -> {
            corpos.add(new String(troca.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            boolean primeiro = pedidos.incrementAndGet() == 1;
            byte[] resposta = (primeiro ? "{\"error\":\"limite\"}"
                    : "data: {\"choices\":[{\"delta\":{\"content\":\"Olá, \"}}]}\n\n"
                    + "data: {\"choices\":[{\"delta\":{\"content\":\"tudo certo.\"},\"finish_reason\":\"stop\"}]}\n\n"
                    + "data: {\"choices\":[],\"usage\":{\"prompt_tokens\":7,\"completion_tokens\":3}}\n\ndata: [DONE]\n\n").getBytes(StandardCharsets.UTF_8);
            troca.getResponseHeaders().add("Content-Type", primeiro ? "application/json" : "text/event-stream");
            if (primeiro) troca.getResponseHeaders().add("Retry-After", "1");
            troca.sendResponseHeaders(primeiro ? 429 : 200, resposta.length);
            try (OutputStream saida = troca.getResponseBody()) {
                saida.write(resposta);
            }
        });
        servidor.start();
        String base = "http://127.0.0.1:" + servidor.getAddress().getPort() + "/v1";
        LugiaProvedorCompativel p = new LugiaProvedorCompativel("exemplo", "Exemplo IA", base, "sk-teste", List.of("modelo-a"), false, true, "EUA", json);

        StringBuilder transmitido = new StringBuilder();
        LugiaResposta r = p.conversar("modelo-a", "sistema", historico(), transmitido::append);

        assertEquals(2, pedidos.get(), "o 429 é repetido");
        assertEquals("Olá, tudo certo.", transmitido.toString());
        assertEquals("Olá, tudo certo.", r.getTexto());
        assertEquals("stop", r.getMotivo());
        assertEquals("modelo-a", json.readTree(corpos.get(1)).path("model").asString());
        assertTrue(json.readTree(corpos.get(1)).path("stream").asBoolean());
    }

    @Test
    void openRouterComListaFechadaMandaOnlyESemFallback() {
        LugiaOpenRouterProvider p = new LugiaOpenRouterProvider(props("qwen/qwen3-coder:free,openrouter/free"), json,
                "{\"qwen/qwen3-coder:free\":[\"provedor-a/us\",\" \",\"provedor-b/eu\"]}");
        ObjectNode corpo = p.corpo("qwen/qwen3-coder:free", "s", historico());
        assertEquals("deny", corpo.path("provider").path("data_collection").asString());
        assertEquals("provedor-a/us", corpo.path("provider").path("only").path(0).asString());
        assertEquals(2, corpo.path("provider").path("only").size());
        assertFalse(corpo.path("provider").path("allow_fallbacks").asBoolean(true));
        assertTrue(corpo.path("provider").has("allow_fallbacks"));
        ObjectNode semLista = p.corpo("openrouter/free", "s", historico());
        assertFalse(semLista.path("provider").has("only"), "os modelos de hoje continuam como estão");
        assertFalse(semLista.path("provider").has("allow_fallbacks"));
        assertEquals(List.of("qwen/qwen3-coder:free", "openrouter/free"), p.modelos());
    }

    @Test
    void modeloChinesSemListaSomeDosModelos() {
        LugiaOpenRouterProvider p = new LugiaOpenRouterProvider(
                props("deepseek/deepseek-chat-v3:free,qwen/qwen3-coder:free,moonshotai/kimi-k2:free,z-ai/glm-4.5-air:free,meta-llama/llama-3.3-70b-instruct:free,openrouter/free"),
                json, "{\"qwen/qwen3-coder:free\":[]}");
        assertEquals(List.of("meta-llama/llama-3.3-70b-instruct:free", "openrouter/free"), p.modelos(), "lista vazia conta como sem lista");
        assertTrue(LugiaOpenRouterProvider.chines("tngtech/DeepSeek-R1T-Chimera:free"));
        assertFalse(LugiaOpenRouterProvider.chines("mistralai/mistral-small"));
    }

    @Test
    void listaDeEndpointsInvalidaDerrubaAPartida() {
        assertThrows(IllegalStateException.class, () -> new LugiaOpenRouterProvider(props("openrouter/free"), json, "[]"));
        assertThrows(IllegalStateException.class, () -> new LugiaOpenRouterProvider(props("openrouter/free"), json, "{\"m\":\"x\"}"));
        assertThrows(IllegalStateException.class, () -> new LugiaOpenRouterProvider(props("openrouter/free"), json, "{"));
    }

    static LugiaProperties props(String modelosOpenrouter) {
        return new LugiaProperties("", "", "", "", "", "", 1, "", "", "", "", "", "", "", "",
                "sk-or", modelosOpenrouter, "", "", "", "", "", "");
    }

    private static List<LugiaMensagemDto> historico() {
        LugiaParteDto parte = new LugiaParteDto();
        parte.setTipo(LugiaParteDto.TEXTO);
        parte.setTexto("Oi");
        LugiaMensagemDto m = new LugiaMensagemDto();
        m.setPapel(LugiaMensagemDto.USUARIO);
        m.setPartes(Collections.singletonList(parte));
        return Collections.singletonList(m);
    }
}
