package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.CentralEntregasDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.CentralEntregasService;
import br.com.nord_tool_backend.service.GithubOAuthService;
import br.com.nord_tool_backend.service.github.GithubCliente;
import tools.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Central da Equipe v2. Uma foto da organização no GitHub, guardada por alguns segundos e dividida entre quem está
 * vendo, para respeitar o limite da API. Merge é manual e revalidado ao confirmar.
 */
@Service
@Slf4j
public class CentralEntregasServiceImpl implements CentralEntregasService {

    static final List<String> REPOSITORIOS = List.of("nord-tool-scripts-sql", "nord-tool-backend",
            "nord-tool-frontend", "nord-center-infra-agent");
    private static final String ORG_NORD = "nord-center-org";
    private static final String WORKFLOWS = ".github/workflows/";
    private static final Map<String, Map<String, Set<String>>> CI_OBRIGATORIO = Map.of(
            "nord-tool-scripts-sql", Map.of(WORKFLOWS + "pipeline.yml", Set.of("Validação SQL", "Secret Scanning")),
            "nord-tool-backend", Map.of(WORKFLOWS + "pipeline-dev.yml", Set.of("Build & Testes", "Qualidade de Código", "Secret Scanning")),
            "nord-tool-frontend", Map.of(WORKFLOWS + "pipeline.yml", Set.of("Lint, Build & Testes", "Secret Scanning")),
            "nord-center-infra-agent", Map.of(WORKFLOWS + "mcp-ci.yml", Set.of("mcp-build"), WORKFLOWS + "specs.yml", Set.of("specs")));
    static final int MAX_ABERTOS = 20;
    static final int MAX_MESCLADOS = 8;
    static final int MAX_EXECUCOES = 8;
    static final Duration JANELA_MESCLADOS = Duration.ofDays(7);
    private static final Set<String> FALHAS = Set.of("failure", "timed_out", "action_required", "startup_failure", "cancelled", "stale");

    private final GithubCliente github;
    private final AutorizacaoService autorizacao;
    private final Duration validade;
    private final Clock relogio;
    private final GithubOAuthService oauth;
    private final boolean mergeLigado;
    private final Object travaMerge = new Object();
    private final Map<String, JobsGuardados> cacheJobs = new LinkedHashMap<>(32, 0.75f, true);

    private static final class JobsGuardados {
        private final Instant ate;
        private final List<CentralEntregasDto.Job> jobs;

        private JobsGuardados(Instant ate, List<CentralEntregasDto.Job> jobs) {
            this.ate = ate;
            this.jobs = jobs;
        }
    }

    private final Map<String, FotoOAuth> fotosOAuth = new LinkedHashMap<>(16, 0.75f, true);

    private static final class FotoOAuth {
        private final CentralEntregasDto dto;
        private final Instant em;

        private FotoOAuth(CentralEntregasDto dto, Instant em) { this.dto = dto; this.em = em; }
    }

    private CentralEntregasDto foto;
    private Instant fotoEm = Instant.EPOCH;

    @Autowired
    public CentralEntregasServiceImpl(GithubCliente github, AutorizacaoService autorizacao, GithubOAuthService oauth,
                                      @Value("${nord-tool.github.ttl-seconds:20}") long ttlSegundos,
                                      @Value("${nord-tool.github.merge-habilitado:false}") boolean mergeLigado) {
        this(github, autorizacao, Duration.ofSeconds(Math.max(5, ttlSegundos)), Clock.systemUTC(), oauth, mergeLigado);
    }

    CentralEntregasServiceImpl(GithubCliente github, AutorizacaoService autorizacao, Duration validade, Clock relogio) {
        this(github, autorizacao, validade, relogio, null, false);
    }

    CentralEntregasServiceImpl(GithubCliente github, AutorizacaoService autorizacao, Duration validade, Clock relogio,
                              GithubOAuthService oauth, boolean mergeLigado) {
        this.github = github;
        this.autorizacao = autorizacao;
        this.validade = validade;
        this.relogio = relogio;
        this.oauth = oauth;
        this.mergeLigado = mergeLigado;
    }

    @Override
    public CentralEntregasDto entregas() {
        autorizacao.exigir(Modulo.CENTRAL_EQUIPE, Acao.ADMIN);
        GithubOAuthService.Conexao conexao = conexao().orElse(null);
        CentralEntregasDto origem = buscarFoto(conexao);
        CentralEntregasDto resposta = new CentralEntregasDto();
        resposta.setConfigurado(origem.isConfigurado());
        resposta.setOrganizacao(origem.getOrganizacao());
        resposta.setAtualizadoEm(origem.getAtualizadoEm());
        resposta.setErro(origem.getErro());
        resposta.setRepositorios(origem.getRepositorios());
        resposta.setGithubConexaoDisponivel(oauth != null && github.oauthSuportado() && oauth.disponivel());
        resposta.setGithubConectado(conexao != null);
        resposta.setGithubLogin(conexao == null ? null : conexao.login());
        resposta.setMergeHabilitado(mergeLigado && conexao != null);
        return resposta;
    }

    private synchronized CentralEntregasDto buscarFoto(GithubOAuthService.Conexao conexao) {
        Instant agora = relogio.instant();
        if (conexao == null && github.configurado()) {
            if (foto == null || !agora.isBefore(fotoEm.plus(validade))) {
                foto = consultar(agora, github.organizacao(), github::get);
                fotoEm = agora;
            }
            return foto;
        }
        if (conexao == null) return new CentralEntregasDto();
        String chave = conexao.chaveCache();
        FotoOAuth guardado = fotosOAuth.get(chave);
        if (guardado != null && agora.isBefore(guardado.em.plus(validade))) return guardado.dto;
        CentralEntregasDto nova = consultar(agora, ORG_NORD, caminho -> github.getComUsuario(caminho, conexao.token()));
        fotosOAuth.put(chave, new FotoOAuth(nova, agora));
        if (fotosOAuth.size() > 16) fotosOAuth.remove(fotosOAuth.keySet().iterator().next());
        return nova;
    }

    private Optional<GithubOAuthService.Conexao> conexao() {
        return oauth != null && github.oauthSuportado() ? oauth.conexaoAtual() : Optional.empty();
    }

    private static void validarRepositorio(String nome) {
        if (!REPOSITORIOS.contains(nome)) throw new EntradaInvalidaException("Repositório fora da Central de Entregas.");
    }

    @Override
    public List<CentralEntregasDto.Job> jobs(String repo, long runId) {
        autorizacao.exigir(Modulo.CENTRAL_EQUIPE, Acao.ADMIN);
        validarRepositorio(repo);
        if (runId <= 0) throw new EntradaInvalidaException("Execução inválida.");
        GithubOAuthService.Conexao conexao = conexao().orElse(null);
        boolean compartilhado = conexao == null;
        if (compartilhado && !github.configurado()) throw new ConflitoException("Conecte ao GitHub para ver as etapas.");
        String org = compartilhado ? github.organizacao() : ORG_NORD;
        String chave = (compartilhado ? "compartilhado" : conexao.chaveCache()) + "/" + org + "/" + repo + "/" + runId;
        synchronized (cacheJobs) {
            Instant agora = relogio.instant();
            JobsGuardados guardados = cacheJobs.get(chave);
            if (guardados != null && agora.isBefore(guardados.ate)) return guardados.jobs;
            String caminho = "/repos/" + org + "/" + repo + "/actions/runs/" + runId + "/jobs?per_page=100";
            try {
                JsonNode itens = (compartilhado ? github.get(caminho) : github.getComUsuario(caminho, conexao.token())).path("jobs");
                if (!itens.isArray()) throw new ConflitoException("O GitHub não retornou as etapas desta execução.");
                List<CentralEntregasDto.Job> detalhes = new ArrayList<>();
                for (JsonNode item : itens) detalhes.add(detalharJob(item));
                List<CentralEntregasDto.Job> resposta = List.copyOf(detalhes);
                cacheJobs.put(chave, new JobsGuardados(agora.plusSeconds(7), resposta));
                if (cacheJobs.size() > 64) cacheJobs.remove(cacheJobs.keySet().iterator().next());
                return resposta;
            } catch (GithubCliente.GithubFalha e) {
                throw new ConflitoException(e.getMessage());
            }
        }
    }

    private CentralEntregasDto.Job detalharJob(JsonNode item) {
        CentralEntregasDto.Job job = new CentralEntregasDto.Job();
        job.setId(item.path("id").asLong());
        job.setNome(item.path("name").asString(""));
        job.setStatus(item.path("status").asString(null));
        job.setConclusao(item.path("conclusion").asString(null));
        job.setUrl(linkGithub(item.path("html_url").asString(null)));
        for (JsonNode passo : item.path("steps")) {
            CentralEntregasDto.Etapa etapa = new CentralEntregasDto.Etapa();
            etapa.setNome(passo.path("name").asString(""));
            etapa.setStatus(passo.path("status").asString(null));
            etapa.setConclusao(passo.path("conclusion").asString(null));
            job.getEtapas().add(etapa);
        }
        return job;
    }

    @Override
    public CentralEntregasDto.ResultadoMerge merge(String repo, int numero, String sha) {
        autorizacao.exigir(Modulo.CENTRAL_EQUIPE, Acao.ADMIN);
        if (!mergeLigado) throw new AcessoNegadoException("O merge não está habilitado para esta conta.");
        GithubOAuthService.Conexao conexao = conexao()
                .orElseThrow(() -> new AcessoNegadoException("Conecte sua conta autorizada do GitHub antes de mesclar."));
        validarRepositorio(repo);
        if (numero <= 0 || sha == null || !sha.matches("[a-fA-F0-9]{40}")) {
            throw new EntradaInvalidaException("Número ou revisão do PR inválidos.");
        }
        String revisao = sha.toLowerCase(Locale.ROOT);
        synchronized (travaMerge) {
            String base = "/repos/" + ORG_NORD + "/" + repo;
            String caminho = base + "/pulls/" + numero;
            try {
                String baseLida = validarPr(github.getComUsuario(caminho, conexao.token()), repo, revisao);
                validarCi(base, repo, revisao, conexao.token());
                // A branch base também pode mudar durante a consulta de CI.
                if (!baseLida.equals(validarPr(github.getComUsuario(caminho, conexao.token()), repo, revisao))) {
                    throw new ConflitoException("A branch de destino mudou durante a validação. Confira o PR novamente.");
                }
                if (conexao().filter(atual -> atual.chaveCache().equals(conexao.chaveCache())).isEmpty()) {
                    throw new AcessoNegadoException("A conexão GitHub mudou. Confira o PR novamente.");
                }
                JsonNode resultado = github.merge(caminho, revisao, conexao.token());
                log.info("Merge confirmado pela Central: github={}, repo={}, pr={}.", conexao.login(), repo, numero);
                return new CentralEntregasDto.ResultadoMerge(true, resultado.path("sha").asString(null));
            } catch (GithubCliente.GithubFalha e) {
                throw new ConflitoException(e.getMessage());
            } finally {
                synchronized (this) { foto = null; fotosOAuth.clear(); }
            }
        }
    }

    private static String validarPr(JsonNode pr, String repo, String revisao) {
        String destino = ORG_NORD + "/" + repo;
        if (!revisao.equals(pr.path("head").path("sha").asString())) {
            throw new ConflitoException("O PR recebeu novos commits. Atualize e confira a revisão.");
        }
        if (!"open".equals(pr.path("state").asString()) || pr.path("merged").asBoolean(true)
                || pr.path("draft").asBoolean(true)
                || !"develop".equals(pr.path("base").path("ref").asString())
                || !destino.equals(pr.path("base").path("repo").path("full_name").asString())
                || !destino.equals(pr.path("head").path("repo").path("full_name").asString())) {
            throw new ConflitoException("Só é possível mesclar PRs abertos, fora de rascunho, do mesmo repositório para develop.");
        }
        if (!pr.path("mergeable").asBoolean(false) || !"clean".equals(pr.path("mergeable_state").asString())) {
            throw new ConflitoException("O GitHub ainda não confirmou um merge limpo. Confira conflitos, branch atrasada e verificações.");
        }
        String base = pr.path("base").path("sha").asString();
        if (!base.matches("[a-f0-9]{40}")) throw new ConflitoException("Não foi possível confirmar a revisão da branch de destino.");
        return base;
    }

    private void validarCi(String base, String repo, String revisao, String token) {
        JsonNode execucoes = github.getComUsuario(base + "/actions/runs?head_sha=" + revisao + "&event=pull_request&per_page=100", token).path("workflow_runs");
        Map<String, Set<String>> obrigatorios = CI_OBRIGATORIO.get(repo);
        Set<String> verificados = new HashSet<>();
        // O endpoint retorna primeiro as execuções mais recentes; nunca use o sucesso de uma execução anterior.
        for (JsonNode execucao : execucoes) {
            String arquivo = execucao.path("path").asString("");
            if (!obrigatorios.containsKey(arquivo) || !revisao.equals(execucao.path("head_sha").asString())
                    || !"pull_request".equals(execucao.path("event").asString()) || !verificados.add(arquivo)) continue;
            long id = execucao.path("id").asLong();
            if (id <= 0 || !"completed".equals(execucao.path("status").asString())
                    || !"success".equals(execucao.path("conclusion").asString())) {
                throw new ConflitoException("O pipeline obrigatório ainda não passou nesta revisão.");
            }
            validarJobs(github.getComUsuario(base + "/actions/runs/" + id + "/jobs?per_page=100", token), obrigatorios.get(arquivo));
        }
        if (!verificados.equals(obrigatorios.keySet())) {
            throw new ConflitoException("Não encontrei todos os pipelines obrigatórios para a revisão atual.");
        }
    }

    private static void validarJobs(JsonNode resultado, Set<String> obrigatorios) {
        Set<String> passou = new HashSet<>();
        JsonNode jobs = resultado.path("jobs");
        if (!jobs.isArray() || resultado.path("total_count").asInt(-1) != jobs.size()) {
            throw new ConflitoException("O GitHub não retornou todos os jobs do pipeline.");
        }
        for (JsonNode job : jobs) {
            String nome = job.path("name").asString();
            String conclusao = job.path("conclusion").asString();
            boolean sucesso = "success".equals(conclusao);
            boolean opcionalSemFalha = !obrigatorios.contains(nome) && Set.of("skipped", "neutral").contains(conclusao);
            if (!"completed".equals(job.path("status").asString()) || !(sucesso || opcionalSemFalha)) {
                throw new ConflitoException("Ainda há jobs pendentes ou com falha. Confira a execução no GitHub.");
            }
            if (sucesso) passou.add(nome);
        }
        if (!passou.containsAll(obrigatorios)) throw new ConflitoException("Falta um job obrigatório aprovado.");
    }

    private CentralEntregasDto consultar(Instant agora, String org, Function<String, JsonNode> consulta) {
        CentralEntregasDto dto = new CentralEntregasDto();
        dto.setConfigurado(true);
        dto.setOrganizacao(org);
        dto.setAtualizadoEm(agora.toString());
        for (String nome : REPOSITORIOS) dto.getRepositorios().add(repositorio(org, nome, agora, consulta));
        return dto;
    }

    private CentralEntregasDto.Repositorio repositorio(String org, String nome, Instant agora, Function<String, JsonNode> consulta) {
        CentralEntregasDto.Repositorio repo = new CentralEntregasDto.Repositorio();
        repo.setNome(nome);
        repo.setUrl(linkGithub("https://github.com/" + org + "/" + nome));
        String base = "/repos/" + org + "/" + nome;
        try {
            for (JsonNode p : consulta.apply(base + "/pulls?state=open&sort=updated&direction=desc&per_page=" + MAX_ABERTOS)) {
                CentralEntregasDto.Pr pr = pr(p);
                pr.setCi(ci(base, p.path("head").path("sha").asString(""), consulta));
                repo.getAbertos().add(pr);
            }
        } catch (GithubCliente.GithubFalha e) {
            repo.setErro(e.getMessage());
        }
        try {
            Instant limite = agora.minus(JANELA_MESCLADOS);
            for (JsonNode p : consulta.apply(base + "/pulls?state=closed&sort=updated&direction=desc&per_page=30")) {
                String mescladoEm = p.path("merged_at").asString(null);
                if (mescladoEm == null || mescladoEm.isEmpty() || "null".equals(mescladoEm)) continue;
                if (Instant.parse(mescladoEm).isBefore(limite)) continue;
                CentralEntregasDto.Pr pr = pr(p);
                pr.setMescladoEm(mescladoEm);
                repo.getMesclados().add(pr);
            }
            repo.getMesclados().sort(Comparator.comparing(CentralEntregasDto.Pr::getMescladoEm).reversed());
            if (repo.getMesclados().size() > MAX_MESCLADOS) {
                repo.setMesclados(new ArrayList<>(repo.getMesclados().subList(0, MAX_MESCLADOS)));
            }
        } catch (GithubCliente.GithubFalha e) {
            if (repo.getErro() == null) repo.setErro(e.getMessage());
        }
        try {
            for (JsonNode e : consulta.apply(base + "/actions/runs?per_page=" + MAX_EXECUCOES).path("workflow_runs")) {
                repo.getExecucoes().add(execucao(e));
            }
        } catch (GithubCliente.GithubFalha e) {
            if (repo.getErro() == null) repo.setErro(e.getMessage());
        }
        return repo;
    }

    private CentralEntregasDto.Pr pr(JsonNode p) {
        CentralEntregasDto.Pr pr = new CentralEntregasDto.Pr();
        pr.setNumero(p.path("number").asInt());
        pr.setTitulo(p.path("title").asString(""));
        pr.setAutor(p.path("user").path("login").asString(null));
        pr.setBranch(p.path("head").path("ref").asString(null));
        pr.setOrigem(pr.getBranch());
        pr.setDestino(p.path("base").path("ref").asString(null));
        pr.setHeadSha(p.path("head").path("sha").asString(null));
        JsonNode mergeavel = p.path("mergeable");
        pr.setMergeavel(mergeavel.isBoolean() ? mergeavel.asBoolean() : null);
        pr.setUrl(linkGithub(p.path("html_url").asString(null)));
        pr.setRascunho(p.path("draft").asBoolean(false));
        pr.setAtualizadoEm(p.path("updated_at").asString(null));
        return pr;
    }

    /** Resumo dos checks do último commit do PR. Um check sem resposta não derruba o painel. */
    String ci(String base, String sha, Function<String, JsonNode> consulta) {
        if (sha.isEmpty()) return "SEM_CI";
        JsonNode runs;
        try {
            runs = consulta.apply(base + "/commits/" + sha + "/check-runs?per_page=100").path("check_runs");
        } catch (GithubCliente.GithubFalha e) {
            return "SEM_CI";
        }
        return resumoCi(runs);
    }

    static String resumoCi(JsonNode runs) {
        if (runs == null || runs.size() == 0) return "SEM_CI";
        boolean rodando = false;
        boolean sucesso = false;
        boolean inconclusivo = false;
        for (JsonNode c : runs) {
            String conclusao = c.path("conclusion").asString("");
            if (!"completed".equals(c.path("status").asString())) rodando = true;
            else if (FALHAS.contains(conclusao)) return "FALHA";
            else if ("success".equals(conclusao)) sucesso = true;
            else if (!Set.of("skipped", "neutral").contains(conclusao)) inconclusivo = true;
        }
        return rodando ? "RODANDO" : sucesso && !inconclusivo ? "SUCESSO" : "SEM_CI";
    }

    private CentralEntregasDto.Execucao execucao(JsonNode e) {
        CentralEntregasDto.Execucao x = new CentralEntregasDto.Execucao();
        x.setId(e.path("id").asLong());
        x.setNome(e.path("name").asString(""));
        x.setBranch(e.path("head_branch").asString(null));
        x.setEvento(e.path("event").asString(null));
        x.setStatus(e.path("status").asString(null));
        String conclusao = e.path("conclusion").asString(null);
        x.setConclusao(conclusao == null || "null".equals(conclusao) ? null : conclusao);
        String msg = e.path("head_commit").path("message").asString("");
        int quebra = msg.indexOf('\n');
        x.setCommit(quebra >= 0 ? msg.substring(0, quebra) : msg);
        x.setIniciadoEm(e.path("run_started_at").asString(null));
        x.setAtualizadoEm(e.path("updated_at").asString(null));
        x.setUrl(linkGithub(e.path("html_url").asString(null)));
        return x;
    }

    /** Só links do próprio GitHub chegam à tela. */
    static String linkGithub(String url) {
        return url != null && url.startsWith("https://github.com/") ? url : null;
    }
}
