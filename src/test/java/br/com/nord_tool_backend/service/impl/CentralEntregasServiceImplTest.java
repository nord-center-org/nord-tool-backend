package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.CentralEntregasDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.GithubOAuthService;
import br.com.nord_tool_backend.service.github.GithubCliente;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CentralEntregasServiceImplTest {
    private static final ObjectMapper JSON = new JsonMapper();
    private static final Instant AGORA = Instant.parse("2026-12-05T13:00:00Z");
    private static final String ORG = "nord-center-org";
    private static final String REPO = "nord-tool-scripts-sql";
    private static final String BASE = "/repos/" + ORG + "/" + REPO;
    private static final String ABERTOS = "/pulls?state=open&sort=updated&direction=desc&per_page=20";
    private static final String PR = BASE + "/pulls/7";
    private static final String SHA = "aa".repeat(20);
    private static final String CHECK = BASE + "/actions/runs?head_sha=" + SHA + "&event=pull_request&per_page=100";
    private static final String OAUTH_TK = "ghu_sintetico";
    private static final String JOBS = BASE + "/actions/runs/99/jobs?per_page=100";

    private final GithubCliente github = mock(GithubCliente.class);
    private final GithubOAuthService oauth = mock(GithubOAuthService.class);
    private final AutorizacaoService autorizacao = mock(AutorizacaoService.class);
    private final AtomicReference<Instant> agora = new AtomicReference<>(AGORA);
    private final Clock relogio = new Clock() {
        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return agora.get(); }
    };
    private final CentralEntregasServiceImpl service =
            new CentralEntregasServiceImpl(github, autorizacao, Duration.ofSeconds(20), relogio);

    private static JsonNode json(String texto) {
        try {
            return JSON.readTree(texto.replace('\'', '"'));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void organizacaoComUmRepo() {
        when(github.configurado()).thenReturn(true);
        when(github.organizacao()).thenReturn(ORG);
        when(github.get(anyString())).thenReturn(json("{'workflow_runs':[]}"));
        when(github.get(BASE + ABERTOS)).thenReturn(json("["
                + "{'number':7,'title':'feat: x','user':{'login':'ana'},'head':{'ref':'feature-x','sha':'abc'},"
                + "'html_url':'https://github.com/org/app/pull/7','draft':false,'updated_at':'2026-12-05T12:30:00Z'}]"));
        when(github.get(BASE + "/commits/abc/check-runs?per_page=100")).thenReturn(json(
                "{'check_runs':[{'status':'completed','conclusion':'success'},{'status':'completed','conclusion':'failure'}]}"));
        when(github.get(BASE + "/pulls?state=closed&sort=updated&direction=desc&per_page=30")).thenReturn(json("["
                + "{'number':5,'title':'recente','merged_at':'2026-12-04T10:00:00Z','html_url':'https://github.com/org/app/pull/5'},"
                + "{'number':4,'title':'fechado sem merge','merged_at':null},"
                + "{'number':3,'title':'antigo','merged_at':'2026-11-20T10:00:00Z'},"
                + "{'number':6,'title':'mais recente','merged_at':'2026-12-05T09:00:00Z','html_url':'javascript:alert(1)'}]"));
        when(github.get(BASE + "/actions/runs?per_page=8")).thenReturn(json("{'workflow_runs':[{'id':99,'name':'Pipeline',"
                + "'head_branch':'develop','event':'push','status':'in_progress','conclusion':null,"
                + "'head_commit':{'message':'feat: y\\n\\ncorpo'},'html_url':'https://github.com/org/app/actions/runs/99'}]}"));
    }

    @Test
    void exigeAdminDaCentralAntesDeConsultar() {
        doThrow(new AcessoNegadoException("negado")).when(autorizacao).exigir(Modulo.CENTRAL_EQUIPE, Acao.ADMIN);
        assertThrows(AcessoNegadoException.class, service::entregas);
        verify(github, never()).get(anyString());
    }

    @Test
    void semTokenOuOrganizacaoAvisaQueNaoEstaConfigurado() {
        when(github.configurado()).thenReturn(false);
        CentralEntregasDto dto = service.entregas();
        assertFalse(dto.isConfigurado());
        assertTrue(dto.getRepositorios().isEmpty());
        verify(github, never()).get(anyString());
    }

    @Test
    void montaPrsAbertosComCiMescladosDaSemanaEActions() {
        organizacaoComUmRepo();
        CentralEntregasDto dto = service.entregas();

        assertTrue(dto.isConfigurado());
        assertEquals(CentralEntregasServiceImpl.REPOSITORIOS, dto.getRepositorios().stream().map(CentralEntregasDto.Repositorio::getNome).collect(java.util.stream.Collectors.toList()));
        CentralEntregasDto.Repositorio app = dto.getRepositorios().get(0);
        assertEquals(REPO, app.getNome());
        assertEquals(1, app.getAbertos().size());
        assertEquals("FALHA", app.getAbertos().get(0).getCi());
        assertEquals("feature-x", app.getAbertos().get(0).getBranch());
        assertEquals(2, app.getMesclados().size(), "só mesclados nos últimos 7 dias");
        assertEquals(6, app.getMesclados().get(0).getNumero(), "mais recente primeiro");
        assertNull(app.getMesclados().get(0).getUrl(), "link fora do GitHub não chega à tela");
        CentralEntregasDto.Execucao run = app.getExecucoes().get(0);
        assertEquals("in_progress", run.getStatus());
        assertNull(run.getConclusao());
        assertEquals("feat: y", run.getCommit(), "só a primeira linha do commit");
    }

    @Test
    void guardaAFotoPorAlgunsSegundosEDepoisConsultaDeNovo() {
        organizacaoComUmRepo();
        service.entregas();
        agora.set(AGORA.plusSeconds(10));
        service.entregas();
        verify(github, times(1)).get(BASE + ABERTOS);
        agora.set(AGORA.plusSeconds(21));
        service.entregas();
        verify(github, times(2)).get(BASE + ABERTOS);
    }

    @Test
    void falhaNumRepositorioNaoDerrubaOPainel() {
        organizacaoComUmRepo();
        when(github.get(BASE + "/actions/runs?per_page=8")).thenThrow(new GithubCliente.GithubFalha("limite"));
        CentralEntregasDto dto = service.entregas();
        assertEquals("limite", dto.getRepositorios().get(0).getErro());
        assertEquals(1, dto.getRepositorios().get(0).getAbertos().size());
        assertNull(dto.getErro());
    }

    @Test
    void falhaEmTodosRepositoriosAindaMantemAsQuatroEntradas() {
        when(github.configurado()).thenReturn(true);
        when(github.organizacao()).thenReturn("org");
        when(github.get(anyString())).thenThrow(new GithubCliente.GithubFalha("O token do GitHub é inválido ou expirou."));
        CentralEntregasDto dto = service.entregas();
        assertEquals(4, dto.getRepositorios().size());
        assertTrue(dto.getRepositorios().stream().allMatch(r -> "O token do GitHub é inválido ou expirou.".equals(r.getErro())));
    }

    @Test
    void resumoDoCi() {
        assertEquals("SEM_CI", CentralEntregasServiceImpl.resumoCi(json("[]")));
        assertEquals("SUCESSO", CentralEntregasServiceImpl.resumoCi(json("[{'status':'completed','conclusion':'success'},{'status':'completed','conclusion':'skipped'}]")));
        assertEquals("RODANDO", CentralEntregasServiceImpl.resumoCi(json("[{'status':'completed','conclusion':'success'},{'status':'in_progress'}]")));
        assertEquals("FALHA", CentralEntregasServiceImpl.resumoCi(json("[{'status':'in_progress'},{'status':'completed','conclusion':'timed_out'}]")));
    }

    private CentralEntregasServiceImpl comMerge(long conta, boolean habilitado) {
        when(oauth.conexaoAtual()).thenReturn(conta == 42
                ? Optional.of(new GithubOAuthService.Conexao("dono", OAUTH_TK, "sessao")) : Optional.empty());
        return new CentralEntregasServiceImpl(github, autorizacao, Duration.ofSeconds(20), relogio, oauth, habilitado);
    }

    private JsonNode prAtual(String sha) {
        return json("{'state':'open','merged':false,'draft':false,'mergeable':true,'mergeable_state':'clean',"
                + "'base':{'ref':'develop','sha':'" + "cc".repeat(20) + "','repo':{'full_name':'" + ORG + "/" + REPO + "'}},"
                + "'head':{'sha':'" + sha + "','repo':{'full_name':'" + ORG + "/" + REPO + "'}}}");
    }

    private void configuraMerge(String atual, String conclusao) {
        when(github.organizacao()).thenReturn(ORG);
        when(github.oauthSuportado()).thenReturn(true);
        when(github.getComUsuario(PR, OAUTH_TK)).thenReturn(prAtual(atual));
        when(github.getComUsuario(CHECK, OAUTH_TK)).thenReturn(json("{'workflow_runs':[{'id':99,'path':'.github/workflows/pipeline.yml',"
                + "'event':'pull_request','head_sha':'" + SHA + "','status':'completed','conclusion':'" + conclusao + "'}]}"));
    }

    @Test
    void leituraContinuaDisponivelSemMergeEPermissaoNuncaVazaPeloCache() {
        organizacaoComUmRepo();
        when(github.oauthSuportado()).thenReturn(true);
        when(github.getComUsuario(anyString(), eq(OAUTH_TK))).thenReturn(json("[]"));
        CentralEntregasServiceImpl leitor = comMerge(42, true);
        CentralEntregasDto dono = leitor.entregas();
        when(oauth.conexaoAtual()).thenReturn(Optional.empty());
        assertTrue(dono.isMergeHabilitado());
        assertFalse(leitor.entregas().isMergeHabilitado());
        when(github.configurado()).thenReturn(false);
        assertTrue(dono.isConfigurado());
        assertFalse(leitor.entregas().isConfigurado(), "dados do OAuth não saem da sessão");
        when(github.configurado()).thenReturn(true);
        assertTrue(service.entregas().isConfigurado());
        assertFalse(service.entregas().isMergeHabilitado());
    }

    @Test
    void mergeExigeContaHabilitadaMesmoParaOutroAdmin() {
        configuraMerge(SHA, "success");
        assertThrows(AcessoNegadoException.class, () -> comMerge(43, true).merge(REPO, 7, SHA));
        assertThrows(AcessoNegadoException.class, () -> comMerge(42, false).merge(REPO, 7, SHA));
        verify(github, never()).getComUsuario(anyString(), anyString());
    }

    @Test
    void mergeRejeitaRepositorioForaDaListaENumeroInvalido() {
        configuraMerge(SHA, "success");
        CentralEntregasServiceImpl dono = comMerge(42, true);
        assertThrows(EntradaInvalidaException.class, () -> dono.merge("../outro", 7, SHA));
        assertThrows(EntradaInvalidaException.class, () -> dono.merge(REPO, 0, SHA));
        assertThrows(EntradaInvalidaException.class, () -> dono.merge(REPO, 7, "abcdef"));
        verify(github, never()).getComUsuario(anyString(), anyString());
    }

    @Test
    void mergeNuncaAceitaRevisaoAntigaOuCiComFalha() {
        configuraMerge("bb".repeat(20), "success");
        CentralEntregasServiceImpl dono = comMerge(42, true);
        assertThrows(ConflitoException.class, () -> dono.merge(REPO, 7, SHA));
        verify(github, never()).getComUsuario(CHECK, OAUTH_TK);
        configuraMerge(SHA, "failure");
        assertThrows(ConflitoException.class, () -> dono.merge(REPO, 7, SHA));
        verify(github, never()).merge(anyString(), anyString(), anyString());
    }

    @Test
    void mergeRecusaRascunhoBranchAtrasadaEFork() {
        configuraMerge(SHA, "success");
        CentralEntregasServiceImpl dono = comMerge(42, true);
        JsonNode pronto = prAtual(SHA);
        for (String troca : new String[]{
                pronto.toString().replace("\"draft\":false", "\"draft\":true"),
                pronto.toString().replace("\"clean\"", "\"behind\""),
                pronto.toString().replace("\"develop\"", "\"master\""),
                pronto.toString().replace("\"head\":{\"sha\":\"" + SHA + "\",\"repo\":{\"full_name\":\"" + ORG,
                        "\"head\":{\"sha\":\"" + SHA + "\",\"repo\":{\"full_name\":\"fork")}) {
            when(github.getComUsuario(PR, OAUTH_TK)).thenReturn(json(troca));
            assertThrows(ConflitoException.class, () -> dono.merge(REPO, 7, SHA));
        }
        verify(github, never()).getComUsuario(CHECK, OAUTH_TK);
        verify(github, never()).merge(anyString(), anyString(), anyString());
    }

    @Test
    void mergeNaoAceitaCiSemTodosOsJobsObrigatorios() {
        configuraMerge(SHA, "success");
        when(github.getComUsuario(JOBS, OAUTH_TK)).thenReturn(json("{'total_count':1,'jobs':[{'name':'Secret Scanning',"
                + "'status':'completed','conclusion':'success'}]}"));
        assertThrows(ConflitoException.class, () -> comMerge(42, true).merge(REPO, 7, SHA));
        verify(github, never()).merge(anyString(), anyString(), anyString());
    }

    @Test
    void mergeRevalidaPrValidaJobsEInvalidaFotoAoConfirmar() {
        organizacaoComUmRepo();
        when(github.getComUsuario(anyString(), eq(OAUTH_TK))).thenReturn(json("{'workflow_runs':[]}"));
        configuraMerge(SHA, "success");
        when(github.getComUsuario(JOBS, OAUTH_TK)).thenReturn(json("{'total_count':3,'jobs':["
                + "{'name':'Validação SQL','status':'completed','conclusion':'success'},"
                + "{'name':'Secret Scanning','status':'completed','conclusion':'success'},"
                + "{'name':'CD','status':'completed','conclusion':'skipped'}]}"));
        when(github.merge(PR, SHA, OAUTH_TK)).thenReturn(json("{'merged':true,'sha':'commit-do-merge'}"));
        CentralEntregasServiceImpl dono = comMerge(42, true);
        dono.entregas();
        CentralEntregasDto.ResultadoMerge r = dono.merge(REPO, 7, SHA);
        assertTrue(r.isMesclado());
        assertEquals("commit-do-merge", r.getSha());
        verify(github, times(2)).getComUsuario(PR, OAUTH_TK);
        dono.entregas();
        verify(github, times(2)).getComUsuario(BASE + ABERTOS, OAUTH_TK);
    }

    @Test
    void consultaEtapasPermitidasComCacheCurtoSemExporLogs() {
        when(github.configurado()).thenReturn(true);
        when(github.organizacao()).thenReturn(ORG);
        when(github.get(JOBS)).thenReturn(json("{'jobs':[{'id':5,'name':'CI','status':'in_progress','conclusion':null,"
                + "'html_url':'javascript:invalido','steps':[{'name':'Build','status':'completed','conclusion':'success'}]}]}"));
        CentralEntregasDto.Job job = service.jobs(REPO, 99).get(0);
        assertEquals("Build", job.getEtapas().get(0).getNome());
        assertEquals("success", job.getEtapas().get(0).getConclusao());
        assertNull(job.getUrl());
        assertNull(job.getConclusao());
        agora.set(AGORA.plusSeconds(6));
        service.jobs(REPO, 99);
        verify(github, times(1)).get(JOBS);
        agora.set(AGORA.plusSeconds(8));
        service.jobs(REPO, 99);
        verify(github, times(2)).get(JOBS);
        assertThrows(EntradaInvalidaException.class, () -> service.jobs("terceiro", 99));
    }

    @Test
    void clienteEnviaTokenSeparadoMetodoEShaConfirmadoSemReusarCredencialDeLeitura() {
        RestTemplate http = new RestTemplate();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(http).build();
        GithubCliente cliente = new GithubCliente(http, "https://api.github.com", "leitura", ORG);
        servidor.expect(requestTo("https://api.github.com" + PR)).andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + OAUTH_TK))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        servidor.expect(requestTo("https://api.github.com" + PR + "/merge")).andExpect(method(HttpMethod.PUT))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + OAUTH_TK))
                .andExpect(content().json("{\"sha\":\"" + SHA + "\",\"merge_method\":\"squash\"}"))
                .andRespond(withSuccess("{\"merged\":true}", MediaType.APPLICATION_JSON));
        assertTrue(cliente.oauthSuportado());
        cliente.getComUsuario(PR, OAUTH_TK);
        assertTrue(cliente.merge(PR, SHA, OAUTH_TK).path("merged").asBoolean());
        servidor.verify();
        assertThrows(GithubCliente.GithubFalha.class, () -> cliente.merge(PR, SHA, "leitura"));
        assertFalse(new GithubCliente(http, "https://api.github.test", "leitura", ORG).oauthSuportado());
    }

    // ---------------------------------------------------------------- GithubCliente (ETag, erros, configuração)


    @Test
    void enviaTokenEReaproveitaARespostaQuandoOGithubResponde304() {
        RestTemplate http = new RestTemplate();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(http).build();
        GithubCliente cliente = new GithubCliente(http, "https://api.github.test/", "tk", "org");
        HttpHeaders comEtag = new HttpHeaders();
        comEtag.setETag("\"v1\"");
        servidor.expect(requestTo("https://api.github.test/orgs/org/repos")).andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer tk"))
                .andRespond(withSuccess("[{\"name\":\"app\"}]", MediaType.APPLICATION_JSON).headers(comEtag));
        servidor.expect(requestTo("https://api.github.test/orgs/org/repos"))
                .andExpect(header(HttpHeaders.IF_NONE_MATCH, "\"v1\""))
                .andRespond(withStatus(HttpStatus.NOT_MODIFIED));

        assertEquals("app", cliente.get("/orgs/org/repos").get(0).path("name").asString());
        assertEquals("app", cliente.get("/orgs/org/repos").get(0).path("name").asString());
        servidor.verify();
    }

    @Test
    void erroDoGithubViraMensagemSeguraParaATela() {
        RestTemplate http = new RestTemplate();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(http).build();
        GithubCliente cliente = new GithubCliente(http, "https://api.github.test", "tk", "org");
        servidor.expect(requestTo("https://api.github.test/x")).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        GithubCliente.GithubFalha falha = assertThrows(GithubCliente.GithubFalha.class, () -> cliente.get("/x"));
        assertEquals("O token do GitHub é inválido ou expirou.", falha.getMessage());
    }

    @Test
    void soEstaConfiguradoComTokenEOrganizacao() {
        assertTrue(new GithubCliente(new RestTemplate(), "https://x", "tk", "org").configurado());
        assertFalse(new GithubCliente(new RestTemplate(), "https://x", " ", "org").configurado());
        assertFalse(new GithubCliente(new RestTemplate(), "https://x", "tk", "").configurado());
    }
}
