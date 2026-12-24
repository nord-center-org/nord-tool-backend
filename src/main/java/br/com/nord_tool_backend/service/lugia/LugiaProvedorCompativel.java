package br.com.nord_tool_backend.service.lugia;

import tools.jackson.databind.ObjectMapper;

import java.util.List;

/**
 * Um provedor compatível com Chat Completions da OpenAI que entra só por configuração (SPEC-10 E02), um por item de
 * {@code LUGIA_PROVEDORES_COMPATIVEIS}. Mesma retentativa em 429/5xx dos provedores fixos.
 */
public class LugiaProvedorCompativel extends LugiaChatCompletionsProvider {

    private final String id;
    private final String nome;
    private final String url;
    private final String chave;
    private final List<String> modelos;
    private final boolean leAnexos;
    private final boolean gratuito;
    private final String sede;
    private final boolean dadosPessoais;

    @SuppressWarnings("java:S107")
    public LugiaProvedorCompativel(String id, String nome, String baseUrl, String chave, List<String> modelos, boolean leAnexos,
                            boolean gratuito, String sede, ObjectMapper json) {
        this(id, nome, baseUrl, chave, modelos, leAnexos, gratuito, sede, false, json);
    }

    @SuppressWarnings("java:S107")
    public LugiaProvedorCompativel(String id, String nome, String baseUrl, String chave, List<String> modelos, boolean leAnexos,
                            boolean gratuito, String sede, boolean dadosPessoais, ObjectMapper json) {
        super(json);
        this.dadosPessoais = dadosPessoais;
        this.id = id;
        this.nome = nome;
        this.url = baseUrl.replaceAll("/+$", "") + "/chat/completions";
        this.chave = chave == null ? "" : chave.trim();
        this.modelos = List.copyOf(modelos);
        this.leAnexos = leAnexos;
        this.gratuito = gratuito;
        this.sede = sede;
    }

    @Override public String id() { return id; }
    @Override public String nome() { return nome; }
    @Override public List<String> modelos() { return modelos; }
    @Override String url() { return url; }
    @Override String chave() { return chave; }
    /** Só entra no modo Automático quem a configuração marca como gratuito (D3: sem custo novo). */
    @Override public boolean gratuito() { return gratuito; }
    @Override public boolean leAnexos() { return leAnexos; }

    /** SPEC-10 E03: só com {@code "dadosPessoais": "sim"} na configuração; o padrão é não receber. */
    @Override public boolean aceitaDadosPessoais(String modelo) { return dadosPessoais; }

    /** País onde a API do provedor roda, como a configuração declara (base da regra de dados da E03). */
    public String sede() { return sede; }
}
