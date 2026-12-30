package br.com.nord_tool_backend.service.marketing;

import br.com.nord_tool_backend.exception.NegocioException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.time.Duration;
import java.util.Optional;

/**
 * Cliente HTTP do ComfyUI ({@code /prompt}, {@code /history} e {@code /view}), no mesmo formato do
 * {@code comfy_client.py} do Open Higgsfield. O endereço e a chave vêm só do ambiente; nenhum dos dois vai para a
 * mensagem de erro nem para o log.
 */
@Component
@Slf4j
public class ComfyClienteHttp implements ComfyCliente {
    private static final String FORA_DO_AR = "O servidor de IA não respondeu. Confira se o ComfyUI está ligado e tente de novo.";

    private final RestTemplate http;
    private final ObjectMapper json;
    private final String base;
    private final String chave;

    @Autowired
    public ComfyClienteHttp(RestTemplateBuilder builder, ObjectMapper json,
                            @Value("${nord-tool.marketing.ia.comfy-url:}") String url,
                            @Value("${nord-tool.marketing.ia.comfy-chave:}") String chave) {
        this(builder.connectTimeout(Duration.ofSeconds(10)).readTimeout(Duration.ofSeconds(120)).build(), json, url, chave);
    }

    ComfyClienteHttp(RestTemplate http, ObjectMapper json, String url, String chave) {
        this.http = http;
        this.json = json;
        String limpo = url == null ? "" : url.trim();
        while (limpo.endsWith("/")) limpo = limpo.substring(0, limpo.length() - 1);
        this.base = limpo.startsWith("http://") || limpo.startsWith("https://") ? limpo : "";
        this.chave = chave == null ? "" : chave.trim();
    }

    @Override
    public boolean configurado() {
        return !base.isEmpty();
    }

    @Override
    public String enviar(JsonNode workflow) {
        ObjectNode corpo = json.createObjectNode();
        corpo.set("prompt", workflow);
        corpo.put("client_id", "nordtool-marketing");
        HttpHeaders h = cabecalhos();
        h.setContentType(MediaType.APPLICATION_JSON);
        String id = ler(trocar(base + "/prompt", HttpMethod.POST, new HttpEntity<>(json.writeValueAsString(corpo), h)))
                .path("prompt_id").asString("");
        if (id.isBlank()) throw new NegocioException("ESTUDIO_IA_RECUSOU", "O servidor de IA não aceitou o pedido.");
        return id;
    }

    @Override
    public Optional<JsonNode> historico(String promptId) {
        String url = UriComponentsBuilder.fromUriString(base).path("/history/{id}").buildAndExpand(promptId).toUriString();
        JsonNode entrada = ler(trocar(url, HttpMethod.GET, new HttpEntity<>(cabecalhos()))).path(promptId);
        return entrada.isObject() ? Optional.of(entrada) : Optional.empty();
    }

    @Override
    public byte[] baixar(String arquivo, String subpasta, String tipo) {
        URI uri = UriComponentsBuilder.fromUriString(base).path("/view").queryParam("filename", arquivo)
                .queryParam("subfolder", subpasta).queryParam("type", tipo).encode().build().toUri();
        try {
            byte[] dados = http.exchange(uri, HttpMethod.GET, new HttpEntity<>(cabecalhos()), byte[].class).getBody();
            return dados == null ? new byte[0] : dados;
        } catch (RestClientException e) {
            log.warn("ComfyUI: falha ao baixar a saída ({})", e.getClass().getSimpleName());
            throw new NegocioException("ESTUDIO_IA_FORA_DO_AR", FORA_DO_AR);
        }
    }

    private HttpHeaders cabecalhos() {
        HttpHeaders h = new HttpHeaders();
        if (!chave.isEmpty()) h.setBearerAuth(chave);
        return h;
    }

    private String trocar(String url, HttpMethod metodo, HttpEntity<?> pedido) {
        try {
            return http.exchange(URI.create(url), metodo, pedido, String.class).getBody();
        } catch (RestClientResponseException e) {
            // O ComfyUI responde 400 com node_errors quando falta um nó ou um peso: o detalhe fica só no log.
            log.warn("ComfyUI recusou com {}: {}", e.getStatusCode().value(), resumo(e.getResponseBodyAsString()));
            throw new NegocioException("ESTUDIO_IA_RECUSOU",
                    "O servidor de IA recusou o pedido. Confira se os nós e os pesos deste modelo estão instalados no ComfyUI.");
        } catch (RestClientException e) {
            log.warn("ComfyUI fora do ar ({})", e.getClass().getSimpleName());
            throw new NegocioException("ESTUDIO_IA_FORA_DO_AR", FORA_DO_AR);
        }
    }

    private JsonNode ler(String corpo) {
        try {
            return corpo == null || corpo.isBlank() ? json.createObjectNode() : json.readTree(corpo);
        } catch (JacksonException e) {
            throw new NegocioException("ESTUDIO_IA_RECUSOU", "O servidor de IA respondeu num formato inesperado.");
        }
    }

    private static String resumo(String corpo) {
        if (corpo == null) return "";
        String uma = corpo.replaceAll("\\s+", " ");
        return uma.length() > 300 ? uma.substring(0, 300) : uma;
    }
}
