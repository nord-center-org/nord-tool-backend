package br.com.nord_tool_backend.service.lugia;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** OpenRouter: um catálogo de modelos com variantes gratuitas (ids terminados em ":free"), via OPENROUTER_API_KEY. */
@Component
@Order(5)
public class LugiaOpenRouterProvider extends LugiaChatCompletionsProvider {

    static final String URL = "https://openrouter.ai/api/v1/chat/completions";

    /** Famílias de modelo de empresas chinesas (DeepSeek, Qwen, Kimi, GLM, MiniMax): só com lista fechada de endpoints (D1). */
    private static final Pattern MODELO_CHINES = Pattern.compile("(^|[/:._-])(deepseek|qwen|qwq|moonshot|kimi|glm|zhipu|z-ai|thudm|minimax)");

    private final LugiaProperties props;
    private final Map<String, List<String>> endpoints;

    public LugiaOpenRouterProvider(LugiaProperties props, ObjectMapper json) {
        this(props, json, "");
    }

    @Autowired
    public LugiaOpenRouterProvider(LugiaProperties props, ObjectMapper json, @Value("${nord-tool.lugia.openrouter-endpoints:}") String endpoints) {
        super(json);
        this.props = props;
        this.endpoints = lerEndpoints(endpoints, json);
    }

    @Override public String id() { return "openrouter"; }
    @Override public String nome() { return "OpenRouter"; }
    @Override String url() { return URL; }
    @Override String chave() { return props.getOpenrouterApiKey(); }

    /**
     * Os modelos de LUGIA_MODELOS_OPENROUTER, menos os de empresa chinesa sem lista em LUGIA_OPENROUTER_ENDPOINTS: esses
     * não aparecem no seletor, não entram no Automático e, pedidos por id, são recusados sem chamar o OpenRouter.
     */
    @Override
    public List<String> modelos() {
        return props.getModelosOpenrouter().stream().filter(m -> !chines(m) || endpoints.containsKey(m)).collect(Collectors.toList());
    }

    /**
     * SPEC-10 E03: modelo de empresa chinesa (mesmo com lista fechada) e os roteadores do próprio OpenRouter
     * ({@code openrouter/free}, que escolhe sozinho entre os gratuitos e pode cair num deles) não recebem dado pessoal.
     */
    @Override
    public boolean aceitaDadosPessoais(String modelo) {
        return modelo != null && !chines(modelo) && !modelo.toLowerCase(Locale.ROOT).startsWith("openrouter/");
    }

    static boolean chines(String modelo) {
        return MODELO_CHINES.matcher(modelo.toLowerCase(Locale.ROOT)).find();
    }

    /**
     * SPEC-20 E07: com "deny", o OpenRouter só encaminha a provedores que não guardam nem treinam com o pedido. Volta
     * para "allow" com LUGIA_OPENROUTER_COLETA_DADOS=allow, se algum modelo gratuito deixar de responder.
     * SPEC-10 E02: um modelo com lista fechada vai com {@code only} igual à lista e sem fallback, para o OpenRouter não
     * sair dos endpoints aprovados nem numa falha.
     */
    @Override
    void completarCorpo(ObjectNode corpo) {
        ObjectNode provider = corpo.putObject("provider").put("data_collection", props.getOpenrouterColetaDados());
        List<String> lista = endpoints.get(corpo.path("model").asString(""));
        if (lista != null) {
            ArrayNode only = provider.putArray("only");
            lista.forEach(only::add);
            provider.put("allow_fallbacks", false);
        }
    }

    /** LUGIA_OPENROUTER_ENDPOINTS: {"modelo": ["endpoint", ...]}. Lista vazia conta como sem lista. JSON inválido derruba a partida. */
    static Map<String, List<String>> lerEndpoints(String configuracao, ObjectMapper json) {
        Map<String, List<String>> mapa = new LinkedHashMap<>();
        if (configuracao == null || configuracao.isBlank()) return mapa;
        JsonNode raiz;
        try {
            raiz = json.readTree(configuracao);
        } catch (Exception e) {
            throw new IllegalStateException("LUGIA_OPENROUTER_ENDPOINTS não é um JSON válido.");
        }
        if (!raiz.isObject()) throw new IllegalStateException("LUGIA_OPENROUTER_ENDPOINTS precisa ser um objeto JSON (modelo → lista de endpoints).");
        for (Map.Entry<String, JsonNode> item : raiz.properties()) {
            if (!item.getValue().isArray()) {
                throw new IllegalStateException("LUGIA_OPENROUTER_ENDPOINTS, modelo " + item.getKey() + ": a lista de endpoints precisa ser um array.");
            }
            List<String> lista = new ArrayList<>();
            item.getValue().forEach(e -> { if (!e.asString("").isBlank()) lista.add(e.asString().trim()); });
            if (!lista.isEmpty()) mapa.put(item.getKey().trim(), Collections.unmodifiableList(lista));
        }
        return Collections.unmodifiableMap(mapa);
    }
}
