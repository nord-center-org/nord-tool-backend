package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.CentralEntregasDto;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.CentralEntregasService;
import br.com.nord_tool_backend.service.github.GithubCliente;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Central da Equipe v2. Uma foto da organização no GitHub, guardada por alguns segundos e dividida entre quem está
 * vendo, para respeitar o limite da API. Só leitura: nada aqui escreve no GitHub.
 */
@Service
public class CentralEntregasServiceImpl implements CentralEntregasService {

    static final int MAX_REPOSITORIOS = 12;
    static final int MAX_ABERTOS = 20;
    static final int MAX_MESCLADOS = 8;
    static final int MAX_EXECUCOES = 8;
    static final Duration JANELA_MESCLADOS = Duration.ofDays(7);
    private static final Set<String> FALHAS = Set.of("failure", "timed_out", "action_required", "startup_failure");

    private final GithubCliente github;
    private final AutorizacaoService autorizacao;
    private final Duration validade;
    private final Clock relogio;

    private CentralEntregasDto foto;
    private Instant fotoEm = Instant.EPOCH;

    @Autowired
    public CentralEntregasServiceImpl(GithubCliente github, AutorizacaoService autorizacao,
                                      @Value("${nord-tool.github.ttl-seconds:20}") long ttlSegundos) {
        this(github, autorizacao, Duration.ofSeconds(Math.max(5, ttlSegundos)), Clock.systemUTC());
    }

    CentralEntregasServiceImpl(GithubCliente github, AutorizacaoService autorizacao, Duration validade, Clock relogio) {
        this.github = github;
        this.autorizacao = autorizacao;
        this.validade = validade;
        this.relogio = relogio;
    }

    @Override
    public CentralEntregasDto entregas() {
        autorizacao.exigir(Modulo.CENTRAL_EQUIPE, Acao.ADMIN);
        if (!github.configurado()) {
            CentralEntregasDto vazio = new CentralEntregasDto();
            vazio.setConfigurado(false);
            return vazio;
        }
        synchronized (this) {
            Instant agora = relogio.instant();
            if (foto == null || !agora.isBefore(fotoEm.plus(validade))) {
                foto = consultar(agora);
                fotoEm = agora;
            }
            return foto;
        }
    }

    private CentralEntregasDto consultar(Instant agora) {
        String org = github.organizacao();
        CentralEntregasDto dto = new CentralEntregasDto();
        dto.setConfigurado(true);
        dto.setOrganizacao(org);
        dto.setAtualizadoEm(agora.toString());
        JsonNode repos;
        try {
            repos = github.get("/orgs/" + org + "/repos?per_page=100&sort=pushed&direction=desc");
        } catch (GithubCliente.GithubFalha e) {
            dto.setErro(e.getMessage());
            return dto;
        }
        List<JsonNode> ativos = new ArrayList<>();
        for (JsonNode r : repos) {
            if (!r.path("archived").asBoolean(false) && !r.path("disabled").asBoolean(false)) ativos.add(r);
        }
        ativos.sort(Comparator.comparing((JsonNode r) -> r.path("pushed_at").asText("")).reversed());
        for (JsonNode r : ativos.subList(0, Math.min(MAX_REPOSITORIOS, ativos.size()))) {
            dto.getRepositorios().add(repositorio(org, r, agora));
        }
        return dto;
    }

    private CentralEntregasDto.Repositorio repositorio(String org, JsonNode r, Instant agora) {
        CentralEntregasDto.Repositorio repo = new CentralEntregasDto.Repositorio();
        String nome = r.path("name").asText();
        repo.setNome(nome);
        repo.setUrl(linkGithub(r.path("html_url").asText(null)));
        String base = "/repos/" + org + "/" + nome;
        try {
            for (JsonNode p : github.get(base + "/pulls?state=open&sort=updated&direction=desc&per_page=" + MAX_ABERTOS)) {
                CentralEntregasDto.Pr pr = pr(p);
                pr.setCi(ci(base, p.path("head").path("sha").asText("")));
                repo.getAbertos().add(pr);
            }
            Instant limite = agora.minus(JANELA_MESCLADOS);
            for (JsonNode p : github.get(base + "/pulls?state=closed&sort=updated&direction=desc&per_page=30")) {
                String mescladoEm = p.path("merged_at").asText(null);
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
            for (JsonNode e : github.get(base + "/actions/runs?per_page=" + MAX_EXECUCOES).path("workflow_runs")) {
                repo.getExecucoes().add(execucao(e));
            }
        } catch (GithubCliente.GithubFalha e) {
            repo.setErro(e.getMessage());
        }
        return repo;
    }

    private CentralEntregasDto.Pr pr(JsonNode p) {
        CentralEntregasDto.Pr pr = new CentralEntregasDto.Pr();
        pr.setNumero(p.path("number").asInt());
        pr.setTitulo(p.path("title").asText(""));
        pr.setAutor(p.path("user").path("login").asText(null));
        pr.setBranch(p.path("head").path("ref").asText(null));
        pr.setUrl(linkGithub(p.path("html_url").asText(null)));
        pr.setRascunho(p.path("draft").asBoolean(false));
        pr.setAtualizadoEm(p.path("updated_at").asText(null));
        return pr;
    }

    /** Resumo dos checks do último commit do PR. Um check sem resposta não derruba o painel. */
    String ci(String base, String sha) {
        if (sha.isEmpty()) return "SEM_CI";
        JsonNode runs;
        try {
            runs = github.get(base + "/commits/" + sha + "/check-runs?per_page=100").path("check_runs");
        } catch (GithubCliente.GithubFalha e) {
            return "SEM_CI";
        }
        return resumoCi(runs);
    }

    static String resumoCi(JsonNode runs) {
        if (runs == null || runs.size() == 0) return "SEM_CI";
        boolean rodando = false;
        for (JsonNode c : runs) {
            if (!"completed".equals(c.path("status").asText())) rodando = true;
            else if (FALHAS.contains(c.path("conclusion").asText())) return "FALHA";
        }
        return rodando ? "RODANDO" : "SUCESSO";
    }

    private CentralEntregasDto.Execucao execucao(JsonNode e) {
        CentralEntregasDto.Execucao x = new CentralEntregasDto.Execucao();
        x.setId(e.path("id").asLong());
        x.setNome(e.path("name").asText(""));
        x.setBranch(e.path("head_branch").asText(null));
        x.setEvento(e.path("event").asText(null));
        x.setStatus(e.path("status").asText(null));
        String conclusao = e.path("conclusion").asText(null);
        x.setConclusao(conclusao == null || "null".equals(conclusao) ? null : conclusao);
        String msg = e.path("head_commit").path("message").asText("");
        int quebra = msg.indexOf('\n');
        x.setCommit(quebra >= 0 ? msg.substring(0, quebra) : msg);
        x.setIniciadoEm(e.path("run_started_at").asText(null));
        x.setAtualizadoEm(e.path("updated_at").asText(null));
        x.setUrl(linkGithub(e.path("html_url").asText(null)));
        return x;
    }

    /** Só links do próprio GitHub chegam à tela. */
    static String linkGithub(String url) {
        return url != null && url.startsWith("https://github.com/") ? url : null;
    }
}
