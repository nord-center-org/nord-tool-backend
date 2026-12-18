package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAtualProvider;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.GithubOAuthService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class GithubOAuthServiceImpl implements GithubOAuthService {
    private static final String AUTORIZA = "https://github.com/login/oauth/authorize";
    private static final String TOKEN = "https://github.com/login/oauth/access_token";
    private static final String USUARIO = "https://api.github.com/user";
    private static final String CALLBACK = "/api/v1/nord-tool/central-equipe/entregas/github/callback";
    private static final SecureRandom ALEATORIO = new SecureRandom();
    private static final Base64.Encoder BASE64 = Base64.getUrlEncoder().withoutPadding();
    private static final int CAPACIDADE = 32;

    private final UsuarioAtualProvider usuarioAtual;
    private final AutorizacaoService autorizacao;
    private final RestTemplate http;
    private final ObjectMapper json = new JsonMapper();
    private final Clock relogio;
    private final String clientId;
    private final String clientSecret;
    private final URI redirect;
    private final URI retorno;
    private final long dono;
    private final String loginEsperado;
    private final Map<String, Pendente> pendentes = new HashMap<>();
    private final Map<String, TokenAtivo> tokens = new HashMap<>();
    private final Map<String, String> confirmando = new HashMap<>();

    @Autowired
    public GithubOAuthServiceImpl(UsuarioAtualProvider usuarioAtual, AutorizacaoService autorizacao, RestTemplateBuilder builder,
                                 @Value("${nord-tool.github.oauth.client-id:}") String clientId,
                                 @Value("${nord-tool.github.oauth.client-secret:}") String clientSecret,
                                 @Value("${nord-tool.github.oauth.redirect-url:}") String redirect,
                                 @Value("${nord-tool.github.oauth.return-url:}") String retorno,
                                 @Value("${nord-tool.github.oauth.login:}") String loginEsperado,
                                 @Value("${nord-tool.github.merge-usuario-id:0}") long dono) {
        this(usuarioAtual, autorizacao, builder.connectTimeout(Duration.ofSeconds(8))
                .readTimeout(Duration.ofSeconds(8)).build(), Clock.systemUTC(), clientId, clientSecret,
                redirect, retorno, loginEsperado, dono);
    }

    GithubOAuthServiceImpl(UsuarioAtualProvider usuarioAtual, AutorizacaoService autorizacao, RestTemplate http, Clock relogio,
                          String clientId, String clientSecret, String redirect, String retorno, String loginEsperado, long dono) {
        this.usuarioAtual = usuarioAtual;
        this.autorizacao = autorizacao;
        this.http = http;
        this.relogio = relogio;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirect = endereco(redirect, CALLBACK);
        this.retorno = endereco(retorno, "/central-equipe");
        this.dono = dono;
        this.loginEsperado = loginEsperado;
    }

    private static URI endereco(String raw, String caminho) {
        try {
            URI uri = URI.create(raw);
            return "https".equals(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null
                    && uri.getRawFragment() == null && uri.getRawQuery() == null && caminho.equals(uri.getPath()) ? uri : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private Optional<String> chaveAtual() {
        if (dono <= 0 || clientId.isBlank() || clientSecret.isBlank() || redirect == null || retorno == null
                || !loginEsperado.matches("[a-zA-Z0-9-]{1,39}")) return Optional.empty();
        return usuarioAtual.atual().filter(u -> Long.valueOf(dono).equals(u.getId()) && u.getInicioSessao() != null)
                .map(GithubOAuthServiceImpl::chave);
    }

    private static String chave(UsuarioAutenticado u) {
        return u.getId() + "/" + u.getVersaoSessao() + "/" + u.getInicioSessao();
    }

    @Override public boolean disponivel() { return chaveAtual().isPresent(); }

    @Override
    public synchronized Optional<Conexao> conexaoAtual() {
        limpar();
        return chaveAtual().map(tokens::get).map(t -> t.conexao);
    }

    @Override
    public synchronized Inicio iniciar() {
        autorizacao.exigir(Modulo.CENTRAL_EQUIPE, Acao.ADMIN);
        String sessao = chaveAtual().orElseThrow(() -> new AcessoNegadoException("Conexão GitHub indisponível para esta conta."));
        limpar();
        pendentes.values().removeIf(p -> p.sessao.equals(sessao));
        confirmando.remove(sessao);
        if (pendentes.size() >= CAPACIDADE) throw new ConflitoException("Há autorizações demais. Aguarde antes de tentar novamente.");
        String estado = aleatorio();
        String verificador = aleatorio();
        pendentes.put(estado, new Pendente(sessao, verificador, relogio.instant().plusSeconds(600)));
        URI destino = UriComponentsBuilder.fromUriString(AUTORIZA)
                .queryParam("client_id", clientId).queryParam("redirect_uri", redirect)
                .queryParam("state", estado).queryParam("code_challenge", desafio(verificador))
                .queryParam("code_challenge_method", "S256").queryParam("scope", "offline_access")
                .queryParam("login", loginEsperado).queryParam("allow_signup", false)
                .build().encode().toUri();
        return new Inicio(destino.toString(), estado);
    }

    /** Callback público apenas guarda o código; nunca ativa uma sessão ou retorna o código ao navegador. */
    @Override
    public synchronized URI receber(String estado, String codigo, String erro) {
        limpar();
        if (retorno == null) throw new ConflitoException("Integração GitHub indisponível.");
        Pendente p = estado != null && estado.matches("[A-Za-z0-9_-]{43}") ? pendentes.get(estado) : null;
        if (p == null || p.codigo != null || erro != null || codigo == null || !codigo.matches("[A-Za-z0-9_-]{1,160}")) {
            if (p != null && erro != null) pendentes.remove(estado);
            return UriComponentsBuilder.fromUri(retorno).queryParam("aba", "entregas").queryParam("github", "erro").build().toUri();
        }
        p.codigo = codigo;
        return UriComponentsBuilder.fromUri(retorno).queryParam("aba", "entregas").queryParam("github_retorno", estado).build().toUri();
    }

    @Override
    public String confirmar(String estado) {
        autorizacao.exigir(Modulo.CENTRAL_EQUIPE, Acao.ADMIN);
        String sessao = chaveAtual().orElseThrow(() -> new AcessoNegadoException("Conexão GitHub indisponível para esta conta."));
        Pendente p;
        synchronized (this) {
            limpar();
            p = estado == null ? null : pendentes.get(estado);
            if (p == null || p.codigo == null || !sessao.equals(p.sessao)) {
                throw new ConflitoException("A autorização expirou ou pertence a outra sessão. Conecte novamente nesta aba.");
            }
            pendentes.remove(estado);
            confirmando.put(sessao, estado);
        }
        try {
            TokenAtivo novo = trocarCodigo(p);
            synchronized (this) {
                if (!estado.equals(confirmando.get(sessao))) throw new ConflitoException("A conexão foi substituída ou cancelada.");
                if (tokens.size() >= CAPACIDADE && !tokens.containsKey(sessao)) tokens.remove(tokens.keySet().iterator().next());
                tokens.put(sessao, novo);
            }
            return novo.conexao.login();
        } finally {
            synchronized (this) { confirmando.remove(sessao, estado); }
        }
    }

    private TokenAtivo trocarCodigo(Pendente p) {
        // O callback escreve o corpo sem conversor do RestTemplate para não logar os campos OAuth.
        byte[] dados = String.join("&", campo("client_id", clientId), campo("client_secret", clientSecret),
                campo("code", p.codigo), campo("redirect_uri", redirect.toString()), campo("code_verifier", p.verificador))
                .getBytes(StandardCharsets.UTF_8);
        HttpHeaders cabecalho = new HttpHeaders();
        cabecalho.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        cabecalho.setAccept(java.util.List.of(MediaType.APPLICATION_JSON));
        try {
            JsonNode jd = http.execute(URI.create(TOKEN), HttpMethod.POST, requisicao -> {
                requisicao.getHeaders().putAll(cabecalho);
                requisicao.getBody().write(dados);
            }, resposta -> json.readTree(resposta.getBody()));
            if (jd == null || jd.hasNonNull("error")) throw falha();
            String token = jd.path("access_token").asString("");
            long segundos = jd.path("expires_in").asLong();
            if (!token.startsWith("ghu_") || segundos <= 0) throw falha();
            HttpHeaders api = new HttpHeaders();
            api.setBearerAuth(token);
            api.set("X-GitHub-Api-Version", "2022-11-28");
            JsonNode identidade = http.exchange(USUARIO, HttpMethod.GET, new HttpEntity<>(api), JsonNode.class).getBody();
            String login = identidade == null ? "" : identidade.path("login").asString("");
            if (!loginEsperado.equalsIgnoreCase(login)) {
                throw new AcessoNegadoException("Esta conta GitHub não corresponde à conta autorizada para a Central.");
            }
            return new TokenAtivo(new Conexao(login, token, aleatorio()), relogio.instant().plusSeconds(Math.min(segundos, 28_800)));
        } catch (AcessoNegadoException | ConflitoException e) {
            throw e;
        } catch (RuntimeException e) {
            // Nunca propague resposta/URL do provedor: podem conter códigos.
            throw falha();
        }
    }

    private static String campo(String nome, String valor) {
        return nome + "=" + URLEncoder.encode(valor, StandardCharsets.UTF_8);
    }

    private static ConflitoException falha() {
        return new ConflitoException("O GitHub não confirmou a autorização. Tente conectar novamente.");
    }

    @Override
    public synchronized void desconectar() {
        autorizacao.exigir(Modulo.CENTRAL_EQUIPE, Acao.ADMIN);
        chaveAtual().ifPresent(sessao -> {
            tokens.remove(sessao); confirmando.remove(sessao);
            pendentes.values().removeIf(p -> p.sessao.equals(sessao));
        });
    }

    private void limpar() {
        Instant agora = relogio.instant();
        pendentes.values().removeIf(p -> !agora.isBefore(p.expira));
        tokens.values().removeIf(t -> !agora.isBefore(t.expira));
    }

    private static String aleatorio() {
        byte[] bytes = new byte[32]; ALEATORIO.nextBytes(bytes); return BASE64.encodeToString(bytes);
    }

    private static String desafio(String verificador) {
        try {
            return BASE64.encodeToString(MessageDigest.getInstance("SHA-256").digest(verificador.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível.");
        }
    }

    private static final class Pendente {
        private final String sessao;
        private final String verificador;
        private final Instant expira;
        private String codigo;
        private Pendente(String sessao, String verificador, Instant expira) {
            this.sessao = sessao; this.verificador = verificador; this.expira = expira;
        }
    }

    private static final class TokenAtivo {
        private final Conexao conexao;
        private final Instant expira;
        private TokenAtivo(Conexao conexao, Instant expira) { this.conexao = conexao; this.expira = expira; }
    }
}
