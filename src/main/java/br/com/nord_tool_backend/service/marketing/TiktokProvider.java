package br.com.nord_tool_backend.service.marketing;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * TikTok Login Kit e Content Posting API. Preserva a visibilidade explícita.
 */
@Component
public class TiktokProvider extends ProviderHttp {

    static final String AUTH = "https://www.tiktok.com/v2/auth/authorize/";
    static final String API = "https://open.tiktokapis.com/v2";
    static final String ESCOPOS = "user.info.basic,user.info.stats,video.list,video.publish";
    static final long PARTE = 10L * 1024 * 1024;
    static final int TENTATIVAS = 60;
    static final long PAUSA_MS = 5_000;
    private static final String PUBLICO = "PUBLIC_TO_EVERYONE";
    private static final String PRIVADO = "SELF_ONLY";

    private final String clientKey;
    private final String clientSecret;

    @Autowired
    public TiktokProvider(RestTemplateBuilder builder,
                          @Value("${nord-tool.marketing.tiktok.client-key:}") String clientKey,
                          @Value("${nord-tool.marketing.tiktok.client-secret:}") String clientSecret) {
        this(builder.connectTimeout(Duration.ofSeconds(10)).readTimeout(Duration.ofSeconds(30)).build(), clientKey, clientSecret);
    }

    public TiktokProvider(RestTemplate http, String clientKey, String clientSecret) {
        super(http);
        this.clientKey = clientKey == null ? "" : clientKey.trim();
        this.clientSecret = clientSecret == null ? "" : clientSecret.trim();
    }

    @Override
    public RedeSocial rede() {
        return RedeSocial.TIKTOK;
    }

    @Override
    public boolean configurada() {
        return !clientKey.isEmpty() && !clientSecret.isEmpty();
    }

    @Override
    public String urlAutorizacao(String redirectUri, String state) {
        return AUTH + "?client_key=" + enc(clientKey) + "&scope=" + enc(ESCOPOS) + "&response_type=code&redirect_uri="
                + enc(redirectUri) + "&state=" + enc(state);
    }

    @Override
    public TokensRede conectar(String codigo, String redirectUri) {
        Map<String, String> f = new LinkedHashMap<>();
        f.put("client_key", clientKey);
        f.put("client_secret", clientSecret);
        f.put("code", codigo);
        f.put("grant_type", "authorization_code");
        f.put("redirect_uri", redirectUri);
        return tokens(postForm(API + "/oauth/token/", f), null);
    }

    @Override
    public TokensRede renovar(TokensRede atual) {
        if (atual.getTokenRenovacao() == null) throw new FalhaRedeException("O acesso ao TikTok venceu. Conecte a conta de novo.");
        Map<String, String> f = new LinkedHashMap<>();
        f.put("client_key", clientKey);
        f.put("client_secret", clientSecret);
        f.put("grant_type", "refresh_token");
        f.put("refresh_token", atual.getTokenRenovacao());
        return tokens(postForm(API + "/oauth/token/", f), atual);
    }

    private TokensRede tokens(JsonNode t, TokensRede atual) {
        String acesso = t.path("access_token").asString("");
        if (acesso.isEmpty()) {
            throw new FalhaRedeException("TikTok recusou: " + t.path("error_description").asString(t.path("error").asString("sem acesso")));
        }
        String renovacao = t.path("refresh_token").asString(atual == null ? null : atual.getTokenRenovacao());
        if (atual != null) {
            return new TokensRede(acesso, renovacao, expira(t, "expires_in"), atual.getIdExterno(), atual.getNome(), atual.getFoto());
        }
        JsonNode u = usuario(acesso);
        return new TokensRede(acesso, renovacao, expira(t, "expires_in"), t.path("open_id").asString(u.path("open_id").asString("")),
                u.path("display_name").asString("TikTok"), texto(u.path("avatar_url")));
    }

    private JsonNode usuario(String acesso) {
        JsonNode r = get(API + "/user/info/?fields=open_id,display_name,avatar_url,follower_count,likes_count,video_count", acesso);
        verificar(r);
        return r.at("/data/user");
    }

    /** O TikTok responde 200 com {@code error.code} diferente de "ok" em alguns erros. */
    private void verificar(JsonNode r) {
        String codigo = r.at("/error/code").asString("ok");
        if (!"ok".equals(codigo)) throw new FalhaRedeException("TikTok recusou: " + corta(r.at("/error/message").asString(codigo)));
    }

    @Override
    public PainelRede painel(String acesso, String idExterno) {
        JsonNode u = usuario(acesso);
        ObjectNode corpo = json.createObjectNode().put("max_count", 12);
        JsonNode r = postJson(API + "/video/list/?fields=id,title,video_description,cover_image_url,share_url,view_count,like_count,"
                + "comment_count,create_time", acesso, corpo.toString());
        verificar(r);
        List<PostRede> posts = new ArrayList<>();
        long total = 0;
        for (JsonNode v : r.at("/data/videos")) {
            Long views = numero(v.path("view_count"));
            if (views != null) total += views;
            String titulo = v.path("title").asString(v.path("video_description").asString(""));
            long criado = v.path("create_time").asLong(0);
            posts.add(new PostRede(v.path("id").asString(), titulo, texto(v.path("cover_image_url")), texto(v.path("share_url")),
                    criado > 0 ? java.time.Instant.ofEpochSecond(criado).toString() : null, views, numero(v.path("like_count")),
                    numero(v.path("comment_count"))));
        }
        return new PainelRede(numero(u.path("follower_count")), posts.isEmpty() ? null : total, posts);
    }

    @Override
    public ResultadoPublicacao publicar(String acesso, String idExterno, VideoParaPublicar video) {
        String privacidade = video.isPublico() ? PUBLICO : PRIVADO;
        exigirPrivacidade(infoCriador(acesso), privacidade);
        Preparacao inicio = iniciar(acesso, video, privacidade, false, false, false);
        enviarPartes(inicio.uploadUrl, video);
        String id = aguardar(acesso, inicio.publishId);
        return new ResultadoPublicacao(id == null ? inicio.publishId : id, null, video.isPublico(), null);
    }

    public Map<String, Object> contaFilaPrivada(String acesso) {
        JsonNode info = infoCriador(acesso);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("apelido", info.path("creator_nickname").asString(""));
        r.put("privado", visibilidades(info).contains(PRIVADO));
        r.put("duracaoMaximaSegundos", info.path("max_video_post_duration_sec").asInt(0));
        return r;
    }

    public Preparacao prepararFilaPrivada(String acesso, VideoParaPublicar video, double segundos, boolean marca, boolean ia) {
        JsonNode info = infoCriador(acesso);
        exigirPrivacidade(info, PRIVADO);
        int max = info.path("max_video_post_duration_sec").asInt(0);
        if (!(segundos >= 3 && segundos <= max)) {
            throw new FalhaRedeException("O vídeo não atende à duração que o TikTok permite para esta conta.");
        }
        return iniciar(acesso, video, PRIVADO, true, marca, ia);
    }

    public void enviarFilaPrivada(Preparacao envio, VideoParaPublicar video) {
        enviarPartes(envio.uploadUrl, video);
    }

    public static final class Preparacao {
        public final String publishId;
        private final String uploadUrl;

        Preparacao(String publishId, String uploadUrl) {
            this.publishId = publishId;
            this.uploadUrl = uploadUrl;
        }
    }

    private JsonNode infoCriador(String acesso) {
        JsonNode info = postJson(API + "/post/publish/creator_info/query/", acesso, "{}");
        verificar(info);
        return info.path("data");
    }

    private static List<String> visibilidades(JsonNode dados) {
        List<String> opcoes = new ArrayList<>();
        dados.path("privacy_level_options").forEach(o -> opcoes.add(o.asString()));
        return opcoes;
    }

    private static void exigirPrivacidade(JsonNode dados, String visibilidade) {
        if (!visibilidades(dados).contains(visibilidade)) {
            throw new FalhaRedeException("O TikTok não oferece a visibilidade selecionada nesta conta. Nenhum envio iniciado.");
        }
    }

    private Preparacao iniciar(String acesso, VideoParaPublicar video, String privacidade, boolean privadoFila, boolean marca, boolean ia) {
        long[] partes = partes(video.getTamanho());
        ObjectNode corpo = json.createObjectNode();
        ObjectNode post = corpo.putObject("post_info");
        post.put("title", legenda(video));
        post.put("privacy_level", privacidade);
        post.put("disable_duet", privadoFila);
        post.put("disable_comment", privadoFila);
        post.put("disable_stitch", privadoFila);
        if (privadoFila) {
            post.put("brand_organic_toggle", marca);
            post.put("brand_content_toggle", false);
            post.put("is_aigc", ia);
        }
        ObjectNode fonte = corpo.putObject("source_info");
        fonte.put("source", "FILE_UPLOAD");
        fonte.put("video_size", video.getTamanho());
        fonte.put("chunk_size", partes[0]);
        fonte.put("total_chunk_count", partes[1]);
        JsonNode r = postJson(API + "/post/publish/video/init/", acesso, corpo.toString());
        verificar(r);
        String publishId = r.at("/data/publish_id").asString("");
        String uploadUrl = r.at("/data/upload_url").asString("");
        if (publishId.isEmpty() || publishId.length() > 64 || uploadUrl.isEmpty()) {
            throw new FalhaRedeException("TikTok não confirmou a abertura do envio.");
        }
        return new Preparacao(publishId, uploadUrl);
    }

    /** Tamanho da parte e quantas partes: até 10 MB vai inteiro; acima, partes de 10 MB e a sobra entra na última. */
    static long[] partes(long tamanho) {
        if (tamanho < PARTE) return new long[]{tamanho, 1};
        long total = Math.max(1, tamanho / PARTE);
        return new long[]{PARTE, total};
    }

    private void enviarPartes(String url, VideoParaPublicar video) {
        long[] p = partes(video.getTamanho());
        long tamanho = video.getTamanho();
        for (long i = 0; i < p[1]; i++) {
            long inicio = i * p[0];
            long fim = i == p[1] - 1 ? tamanho - 1 : inicio + p[0] - 1;
            Map<String, String> cab = new LinkedHashMap<>();
            cab.put("Content-Type", video.getTipo());
            cab.put("Content-Range", "bytes " + inicio + "-" + fim + "/" + tamanho);
            RespostaEnvio r = enviarTrecho(url, "PUT", cab, video.getArquivo(), inicio, fim - inicio + 1);
            if (r.status != 201 && r.status != 206 && (r.status < 200 || r.status >= 300)) {
                throw new FalhaRedeException("TikTok recusou o vídeo: " + motivo(r.corpo, r.status));
            }
        }
    }

    /** Não inicia nem reenvia o vídeo: consulta o identificador já persistido. */
    public String consultarFilaPrivada(String acesso, String publishId) {
        ObjectNode corpo = json.createObjectNode().put("publish_id", publishId);
        JsonNode r = postJson(API + "/post/publish/status/fetch/", acesso, corpo.toString());
        verificar(r);
        String status = r.at("/data/status").asString("");
        if ("PUBLISH_COMPLETE".equals(status)) return "PRIVADO";
        if ("FAILED".equals(status)) return "ERRO";
        return "PROCESSANDO";
    }

    /** Só retorna depois de PUBLISH_COMPLETE; nulo significa confirmado sem ID público. */
    private String aguardar(String acesso, String publishId) {
        ObjectNode corpo = json.createObjectNode().put("publish_id", publishId);
        for (int i = 0; i < TENTATIVAS; i++) {
            JsonNode r = postJson(API + "/post/publish/status/fetch/", acesso, corpo.toString());
            verificar(r);
            String status = r.at("/data/status").asString("");
            if ("PUBLISH_COMPLETE".equals(status)) {
                JsonNode ids = r.at("/data/publicaly_available_post_id");
                return ids.isArray() && ids.size() > 0 ? ids.get(0).asString() : null;
            }
            if ("FAILED".equals(status)) {
                throw new FalhaRedeException("TikTok não publicou: " + corta(r.at("/data/fail_reason").asString("falhou")));
            }
            esperar(PAUSA_MS);
        }
        throw new FalhaRedeException("O TikTok ainda não confirmou o post. Confira na conta antes de qualquer novo envio.");
    }

    private static String legenda(VideoParaPublicar v) {
        String titulo = v.getTitulo() == null ? "" : v.getTitulo().trim();
        String legenda = v.getLegenda() == null ? "" : v.getLegenda().trim();
        String tudo;
        if (legenda.isEmpty()) tudo = titulo;
        else if (titulo.isEmpty()) tudo = legenda;
        else tudo = titulo + "\n\n" + legenda;
        return tudo.length() > 2200 ? tudo.substring(0, 2200) : tudo;
    }
}
