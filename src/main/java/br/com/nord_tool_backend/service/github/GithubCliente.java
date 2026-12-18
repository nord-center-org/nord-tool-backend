package br.com.nord_tool_backend.service.github;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Central da Equipe: API REST do GitHub (PRs, checks, Actions e merge manual autorizado). A credencial
 * nunca vai para o log nem para o navegador. Guarda ETags nas consultas de exibição.
 */
@Component @Slf4j
public class GithubCliente {

    private final RestTemplate http;
    private final ObjectMapper json = new JsonMapper();
    private final String url;
    private final String token;
    private final String organizacao;
    private final Map<String, Guardado> cache = new ConcurrentHashMap<>();

    private static final class Guardado {
        private final String etag;
        private final String corpo;

        private Guardado(String etag, String corpo) {
            this.etag = etag;
            this.corpo = corpo;
        }
    }

    /** Falha ao consultar o GitHub (rede, token sem acesso, limite). A mensagem é segura para a tela. */
    public static class GithubFalha extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public GithubFalha(String mensagem) {
            super(mensagem);
        }
    }

    @Autowired
    public GithubCliente(RestTemplateBuilder builder,
                         @Value("${nord-tool.github.url:https://api.github.com}") String url,
                         @Value("${nord-tool.github.token:}") String token,
                         @Value("${nord-tool.github.organizacao:}") String organizacao,
                         @Value("${nord-tool.github.timeout-seconds:8}") long timeoutSegundos) {
        this(builder.connectTimeout(Duration.ofSeconds(timeoutSegundos))
                .readTimeout(Duration.ofSeconds(timeoutSegundos)).build(), url, token, organizacao);
    }

    public GithubCliente(RestTemplate http, String url, String token, String organizacao) {
        this.http = http;
        this.url = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
        this.token = token == null ? "" : token.trim();
        this.organizacao = organizacao == null ? "" : organizacao.trim();
    }

    /** Tem token e organização: dá para consultar. */
    public boolean configurado() {
        return !token.isEmpty() && !organizacao.isEmpty();
    }

    public String organizacao() {
        return organizacao;
    }

    /** GET num caminho da API (ex.: "/repos/org/repo/pulls?state=open"). */
    public JsonNode get(String caminho) {
        return consultar(url, caminho, token, true);
    }

    /** Sem ETag nem leitura de cache durante a confirmação de merge. */
    public JsonNode getComUsuario(String caminho, String tokenUsuario) {
        if (!oauthSuportado() || tokenUsuario == null || !tokenUsuario.startsWith("ghu_")
                || !caminho.matches("/repos/nord-center-org/(nord-tool-scripts-sql|nord-tool-backend|nord-tool-frontend|nord-center-infra-agent)/.+")) {
            throw new GithubFalha("Conexão GitHub inválida para este repositório.");
        }
        return consultar("https://api.github.com", caminho, tokenUsuario, false);
    }

    private JsonNode consultar(String endereco, String caminho, String credencial, boolean cacheado) {
        HttpHeaders cabecalhos = cabecalhos(credencial);
        Guardado anterior = cacheado ? cache.get(caminho) : null;
        if (anterior != null && anterior.etag != null) cabecalhos.setIfNoneMatch(anterior.etag);
        try {
            ResponseEntity<String> r = http.exchange(endereco + caminho, HttpMethod.GET, new HttpEntity<>(cabecalhos), String.class);
            String corpo = r.getBody() == null ? "null" : r.getBody();
            if (r.getStatusCode() == HttpStatus.NOT_MODIFIED && anterior != null) {
                corpo = anterior.corpo;
            } else if (cacheado) {
                if (cache.size() >= 512) cache.clear();
                cache.put(caminho, new Guardado(r.getHeaders().getETag(), corpo));
            }
            return json.readTree(corpo);
        } catch (HttpStatusCodeException e) {
            if (e.getStatusCode() == HttpStatus.NOT_MODIFIED && anterior != null) return ler(anterior.corpo);
            log.warn("GitHub respondeu {} em {}", e.getStatusCode().value(), caminho);
            throw new GithubFalha(mensagem(e.getStatusCode().value()));
        } catch (GithubFalha e) {
            throw e;
        } catch (Exception e) {
            log.warn("Falha ao consultar o GitHub em {}: {}", caminho, e.getClass().getSimpleName());
            throw new GithubFalha("O GitHub não respondeu. Tentamos de novo na próxima atualização.");
        }
    }

    public boolean oauthSuportado() {
        return "https://api.github.com".equals(url) && (organizacao.isEmpty() || "nord-center-org".equals(organizacao));
    }

    /** O serviço já validou identidade, repositório, CI e SHA; o GitHub verifica o SHA atomicamente. */
    public JsonNode merge(String caminhoPr, String sha, String tokenUsuario) {
        if (!oauthSuportado() || tokenUsuario == null || !tokenUsuario.startsWith("ghu_") || !caminhoPr.matches("/repos/nord-center-org/(nord-tool-scripts-sql|nord-tool-backend|nord-tool-frontend|nord-center-infra-agent)/pulls/[1-9][0-9]*")
                || sha == null || !sha.matches("[a-f0-9]{40}")) {
            throw new GithubFalha("Merge do GitHub não configurado para este destino.");
        }
        HttpHeaders headers = cabecalhos(tokenUsuario);
        headers.setContentType(MediaType.APPLICATION_JSON);
        try {
            ResponseEntity<String> resposta = http.exchange(url + caminhoPr + "/merge", HttpMethod.PUT,
                    new HttpEntity<>(Map.of("sha", sha, "merge_method", "squash"), headers), String.class);
            if (resposta.getStatusCode() != HttpStatus.OK) throw new GithubFalha("O GitHub não confirmou o merge.");
            JsonNode resultado = ler(resposta.getBody());
            if (!resultado.path("merged").asBoolean(false)) throw new GithubFalha("O GitHub não confirmou o merge.");
            cache.clear();
            return resultado;
        } catch (HttpStatusCodeException e) {
            if (e.getStatusCode().value() == 409) throw new GithubFalha("A revisão mudou. Atualize o PR antes de tentar novamente.");
            if (e.getStatusCode().value() == 405 || e.getStatusCode().value() == 422) {
                throw new GithubFalha("O GitHub impediu o merge. Confira conflitos, revisões e regras da branch.");
            }
            throw new GithubFalha(mensagem(e.getStatusCode().value()));
        } catch (GithubFalha e) {
            throw e;
        } catch (RuntimeException e) {
            throw new GithubFalha("O GitHub não confirmou o resultado. Confira o status do PR antes de tentar novamente.");
        }
    }

    private static HttpHeaders cabecalhos(String credencial) {
        HttpHeaders valor = new HttpHeaders();
        valor.setBearerAuth(credencial);
        valor.set(HttpHeaders.ACCEPT, "application/vnd.github+json");
        valor.set("X-GitHub-Api-Version", "2022-11-28");
        return valor;
    }

    private JsonNode ler(String corpo) {
        try {
            return json.readTree(corpo);
        } catch (Exception e) {
            throw new GithubFalha("Resposta do GitHub ilegível.");
        }
    }

    static String mensagem(int status) {
        if (status == 401) return "O token do GitHub é inválido ou expirou.";
        if (status == 403 || status == 429) return "O GitHub recusou ou limitou as consultas agora (permissão do token ou limite por hora).";
        if (status == 404) return "Repositório ou organização não encontrada para este token.";
        return "O GitHub respondeu com erro " + status + ".";
    }
}
