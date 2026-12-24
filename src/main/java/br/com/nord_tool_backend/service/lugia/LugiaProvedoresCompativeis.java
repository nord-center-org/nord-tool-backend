package br.com.nord_tool_backend.service.lugia;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

/**
 * Registro dos provedores compatíveis com a OpenAI ligados por configuração (SPEC-10 E02, D2):
 * {@code LUGIA_PROVEDORES_COMPATIVEIS} é uma lista JSON e cada item vira um provedor, sem classe nova. Vazia por padrão.
 * Um item inválido derruba a partida com uma mensagem que diz o item e o campo, para não subir com um provedor pela metade.
 */
@Component
public class LugiaProvedoresCompativeis {

    /** Ids dos provedores com classe própria e dos modos especiais da Lugia: um item da lista não pode repetir nenhum. */
    static final Set<String> IDS_RESERVADOS = Set.of("claude", "openai", "gemini", "groq", "openrouter", "mistral", "nvidia", "ollama",
            "automatico", "agente");
    /** A chave vem de uma variável própria, para a lista nunca mandar a chave de outro serviço do servidor a outro endereço. */
    static final String PREFIXO_CHAVE = "LUGIA_CHAVE_";
    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9-]{0,29}");
    private static final Pattern VARIAVEL = Pattern.compile(PREFIXO_CHAVE + "[A-Z0-9_]{1,40}");

    private final List<LugiaProvedorCompativel> provedores;

    @Autowired
    public LugiaProvedoresCompativeis(@Value("${nord-tool.lugia.provedores-compativeis:}") String configuracao, Environment ambiente,
                                      ObjectMapper json) {
        this(configuracao, variavel -> ambiente.getProperty(variavel, ""), json);
    }

    public LugiaProvedoresCompativeis(String configuracao, UnaryOperator<String> chaves, ObjectMapper json) {
        this.provedores = List.copyOf(ler(configuracao, chaves, json));
    }

    public List<LugiaProvedorCompativel> provedores() { return provedores; }

    private static List<LugiaProvedorCompativel> ler(String configuracao, UnaryOperator<String> chaves, ObjectMapper json) {
        List<LugiaProvedorCompativel> lista = new ArrayList<>();
        if (configuracao == null || configuracao.isBlank()) return lista;
        JsonNode raiz;
        try {
            raiz = json.readTree(configuracao);
        } catch (Exception e) {
            throw new IllegalStateException("LUGIA_PROVEDORES_COMPATIVEIS não é um JSON válido.");
        }
        if (!raiz.isArray()) throw new IllegalStateException("LUGIA_PROVEDORES_COMPATIVEIS precisa ser uma lista JSON.");
        Set<String> vistos = new HashSet<>();
        for (int i = 0; i < raiz.size(); i++) {
            JsonNode item = raiz.get(i);
            String onde = "LUGIA_PROVEDORES_COMPATIVEIS, item " + (i + 1);
            String id = texto(item, "id");
            if (!ID.matcher(id).matches()) throw invalido(onde, "id", "use letras minúsculas, números e hífen");
            onde += " (" + id + ")";
            if (IDS_RESERVADOS.contains(id)) throw invalido(onde, "id", "repete um provedor que já existe");
            if (!vistos.add(id)) throw invalido(onde, "id", "repetido na lista");
            String nome = texto(item, "nome");
            if (nome.isEmpty()) throw invalido(onde, "nome", "obrigatório");
            String baseUrl = texto(item, "baseUrl");
            if (!https(baseUrl)) throw invalido(onde, "baseUrl", "precisa ser uma URL com HTTPS");
            String variavel = texto(item, "chave");
            if (!VARIAVEL.matcher(variavel).matches()) throw invalido(onde, "chave", "o nome da variável precisa começar com " + PREFIXO_CHAVE);
            List<String> modelos = new ArrayList<>();
            item.path("modelos").forEach(m -> { if (!m.asString("").isBlank()) modelos.add(m.asString().trim()); });
            if (modelos.isEmpty()) throw invalido(onde, "modelos", "informe ao menos um modelo");
            String dados = item.has("dadosPessoais") ? texto(item, "dadosPessoais") : "nao";
            if (!"sim".equals(dados) && !"nao".equals(dados)) throw invalido(onde, "dadosPessoais", "use \"sim\" ou \"nao\"");
            lista.add(new LugiaProvedorCompativel(id, nome, baseUrl, chaves.apply(variavel), modelos, item.path("leAnexos").asBoolean(false),
                    item.path("gratuito").asBoolean(false), texto(item, "sede"), "sim".equals(dados), json));
        }
        return lista;
    }

    private static String texto(JsonNode item, String campo) {
        JsonNode v = item.path(campo);
        return v.isString() ? v.asString().trim() : "";
    }

    private static boolean https(String url) {
        try {
            URI u = URI.create(url);
            return "https".equalsIgnoreCase(u.getScheme()) && u.getHost() != null && u.getUserInfo() == null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static IllegalStateException invalido(String onde, String campo, String motivo) {
        return new IllegalStateException(onde + ", campo " + campo + ": " + motivo + ".");
    }
}
