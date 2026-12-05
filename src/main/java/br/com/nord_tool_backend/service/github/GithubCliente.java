package br.com.nord_tool_backend.service.github;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Central da Equipe v2: leitura da API REST do GitHub (PRs, checks e Actions). O token vem de NORD_GITHUB_TOKEN e
 * nunca vai para o log nem para o cliente. Guarda o ETag de cada consulta: respostas 304 não gastam o limite da API.
 */
@Component @Slf4j
public class GithubCliente {

    private final RestTemplate http;
    private final ObjectMapper json = new ObjectMapper();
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
        this(builder.setConnectTimeout(Duration.ofSeconds(timeoutSegundos))
                .setReadTimeout(Duration.ofSeconds(timeoutSegundos)).build(), url, token, organizacao);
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
        HttpHeaders cabecalhos = new HttpHeaders();
        cabecalhos.setBearerAuth(token);
        cabecalhos.set(HttpHeaders.ACCEPT, "application/vnd.github+json");
        cabecalhos.set("X-GitHub-Api-Version", "2022-11-28");
        Guardado anterior = cache.get(caminho);
        if (anterior != null && anterior.etag != null) cabecalhos.setIfNoneMatch(anterior.etag);
        try {
            ResponseEntity<String> r = http.exchange(url + caminho, HttpMethod.GET, new HttpEntity<>(cabecalhos), String.class);
            String corpo = r.getBody() == null ? "null" : r.getBody();
            if (r.getStatusCode() == HttpStatus.NOT_MODIFIED && anterior != null) {
                corpo = anterior.corpo;
            } else {
                cache.put(caminho, new Guardado(r.getHeaders().getETag(), corpo));
            }
            return json.readTree(corpo);
        } catch (HttpStatusCodeException e) {
            if (e.getStatusCode() == HttpStatus.NOT_MODIFIED && anterior != null) return ler(anterior.corpo);
            log.warn("GitHub respondeu {} em {}", e.getRawStatusCode(), caminho);
            throw new GithubFalha(mensagem(e.getRawStatusCode()));
        } catch (GithubFalha e) {
            throw e;
        } catch (Exception e) {
            log.warn("Falha ao consultar o GitHub em {}: {}", caminho, e.getClass().getSimpleName());
            throw new GithubFalha("O GitHub não respondeu. Tentamos de novo na próxima atualização.");
        }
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
