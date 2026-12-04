package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.MarketingRenderForm;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.MarketingRenderService;
import org.springframework.beans.factory.annotation.Autowired;
import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@ConditionalOnProperty(name = "nord.marketing.render.habilitado", havingValue = "true")
public class MarketingRenderServiceImpl implements MarketingRenderService {
    private static final String MANIFESTO = "job.json";
    private static final String VIDEO = "video.mp4";
    private static final String IMAGEM = "imagem.png";
    private static final Pattern ID = Pattern.compile("[1-9][0-9]{0,18}_[0-9a-f-]{36}");
    private final Path raiz;
    private final ObjectMapper json;

    private final AutorizacaoService autorizacao;
    private final Clock relogio;

    @Autowired
    public MarketingRenderServiceImpl(@org.springframework.beans.factory.annotation.Value("${nord.marketing.render.diretorio}") String dir,
                               ObjectMapper json, AutorizacaoService autorizacao) {
        this(dir, json, autorizacao, Clock.systemUTC());
    }

    MarketingRenderServiceImpl(String dir, ObjectMapper json, AutorizacaoService autorizacao, Clock relogio) {
        if (dir == null || dir.trim().isEmpty()) throw new IllegalArgumentException("Diretório de render obrigatório");
        this.raiz = Path.of(dir).toAbsolutePath().normalize();
        this.json = json;
        this.autorizacao = autorizacao;
        this.relogio = relogio;
    }

    @Override
    public synchronized Trabalho criar(MarketingRenderForm form) throws IOException {
        final Long dono = autorizacao.exigir(Modulo.MARKETING, Acao.ESCRITA).getId();
        final Path entrada = raiz.resolve("entrada");
        Files.createDirectories(entrada);
        final List<Path> todos = entradas(entrada);
        long pendentes = todos.stream().filter(p -> "NA_FILA".equals(estado(p.getFileName().toString()))).count();
        long doUsuario = todos.stream().filter(p -> pertence(dono, p.getFileName().toString()))
                .filter(p -> "NA_FILA".equals(estado(p.getFileName().toString()))).count();
        if (pendentes >= 120 || doUsuario >= 12) {
            throw new EntradaInvalidaException("Há peças demais na fila. Aguarde o processamento.");
        }
        final String gancho = normalizar(form.getGancho(), 72);
        final String cta = normalizar(form.getCta(), 50);
        final String roteiro = normalizar(form.getRoteiro(), 440);
        final String voz = form.getVoz() == null ? "pf_dora" : form.getVoz();
        if (!"pf_dora".equals(voz) && !"pm_alex".equals(voz)) throw new EntradaInvalidaException("Voz inválida.");
        final String id = dono + "_" + UUID.randomUUID();
        final Instant agora = relogio.instant();
        final ObjectNode job = json.createObjectNode().put("preset", "caixinha").put("demo_ficticia", true)
                .put("gancho", gancho).put("cta", cta).put("roteiro", roteiro).put("voz", voz)
                .put("criadoEm", agora.toString());
        final Path temporario = Files.createTempDirectory(entrada, ".entrada-");
        try {
            json.writeValue(temporario.resolve(MANIFESTO).toFile(), job);
            Files.move(temporario, entrada.resolve(id), StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temporario.resolve(MANIFESTO));
            Files.deleteIfExists(temporario);
        }
        return new Trabalho(id, "NA_FILA", gancho, agora);
    }

    @Override
    public List<Trabalho> listar() throws IOException {
        final Long dono = autorizacao.exigir(Modulo.MARKETING, Acao.LEITURA).getId();
        List<Path> minhas = entradas(raiz.resolve("entrada")).stream()
                .filter(p -> pertence(dono, p.getFileName().toString())).collect(Collectors.toList());
        List<Trabalho> trabalhos = new java.util.ArrayList<>();
        for (Path caminho : minhas) {
            Path arq = caminho.resolve(MANIFESTO);
            if (!arquivo(arq)) continue;
            JsonNode n = json.readTree(arq.toFile());
            String id = caminho.getFileName().toString();
            trabalhos.add(new Trabalho(id, estado(id), n.path("gancho").asText(),
                    Instant.parse(n.path("criadoEm").asText())));
        }
        return trabalhos.stream().sorted(Comparator.comparing(Trabalho::getCriadoEm).reversed())
                .limit(75).collect(Collectors.toList());
    }

    @Override
    public Path artefato(String id, String nome) {
        final Long dono = autorizacao.exigir(Modulo.MARKETING, Acao.LEITURA).getId();
        if (!pertence(dono, id) || !(VIDEO.equals(nome) || IMAGEM.equals(nome))) {
            throw new NaoEncontradoException("Peça não encontrada.");
        }
        Path entrada = raiz.resolve("entrada").resolve(id);
        Path pronto = raiz.resolve("prontos").resolve(id);
        Path arquivo = pronto.resolve(nome);
        if (!pasta(entrada) || !pasta(pronto) || !arquivo(pronto.resolve("resultado.json")) || !arquivo(arquivo)) {
            throw new NaoEncontradoException("Peça ainda não disponível.");
        }
        return arquivo;
    }

    private List<Path> entradas(Path entrada) throws IOException {
        if (!pasta(entrada)) return java.util.Collections.emptyList();
        try (Stream<Path> stream = Files.list(entrada)) {
            return stream.filter(p -> pasta(p) && ID.matcher(p.getFileName().toString()).matches())
                    .collect(Collectors.toList());
        }
    }

    private String estado(String id) {
        Path pronto = raiz.resolve("prontos").resolve(id);
        if (pasta(pronto) && arquivo(pronto.resolve("resultado.json"))) return "PRONTO_PARA_REVISAO";
        if (arquivo(raiz.resolve("falhas").resolve(id + ".json"))) return "FALHOU";
        return "NA_FILA";
    }

    private static boolean pertence(Long dono, String id) {
        return id != null && ID.matcher(id).matches() && id.startsWith(dono + "_");
    }

    private static boolean pasta(Path p) { return Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS); }
    private static boolean arquivo(Path p) { return Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS); }

    private static String normalizar(String v, int max) {
        if (v == null || v.trim().isEmpty() || v.length() > max || v.chars().anyMatch(Character::isISOControl)) {
            throw new EntradaInvalidaException("Texto de produção inválido.");
        }
        return v.trim();
    }
}
