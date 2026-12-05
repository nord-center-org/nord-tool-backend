package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.CentralEntregasDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.github.GithubCliente;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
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
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Instant AGORA = Instant.parse("2026-12-05T13:00:00Z");
    private static final String BASE = "/repos/org/app";

    private final GithubCliente github = mock(GithubCliente.class);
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
        when(github.organizacao()).thenReturn("org");
        when(github.get("/orgs/org/repos?per_page=100&sort=pushed&direction=desc")).thenReturn(json("["
                + "{'name':'velho','archived':true,'pushed_at':'2026-12-05T12:00:00Z'},"
                + "{'name':'app','html_url':'https://github.com/org/app','pushed_at':'2026-12-05T11:00:00Z'}]"));
        when(github.get(BASE + "/pulls?state=open&sort=updated&direction=desc&per_page=20")).thenReturn(json("["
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
        assertEquals(1, dto.getRepositorios().size(), "repositório arquivado fica de fora");
        CentralEntregasDto.Repositorio app = dto.getRepositorios().get(0);
        assertEquals("app", app.getNome());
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
        verify(github, times(1)).get("/orgs/org/repos?per_page=100&sort=pushed&direction=desc");
        agora.set(AGORA.plusSeconds(21));
        service.entregas();
        verify(github, times(2)).get("/orgs/org/repos?per_page=100&sort=pushed&direction=desc");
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
    void falhaGeralVaiParaATela() {
        when(github.configurado()).thenReturn(true);
        when(github.organizacao()).thenReturn("org");
        when(github.get(anyString())).thenThrow(new GithubCliente.GithubFalha("O token do GitHub é inválido ou expirou."));
        CentralEntregasDto dto = service.entregas();
        assertEquals("O token do GitHub é inválido ou expirou.", dto.getErro());
        assertTrue(dto.getRepositorios().isEmpty());
    }

    @Test
    void resumoDoCi() {
        assertEquals("SEM_CI", CentralEntregasServiceImpl.resumoCi(json("[]")));
        assertEquals("SUCESSO", CentralEntregasServiceImpl.resumoCi(json("[{'status':'completed','conclusion':'success'},{'status':'completed','conclusion':'skipped'}]")));
        assertEquals("RODANDO", CentralEntregasServiceImpl.resumoCi(json("[{'status':'completed','conclusion':'success'},{'status':'in_progress'}]")));
        assertEquals("FALHA", CentralEntregasServiceImpl.resumoCi(json("[{'status':'in_progress'},{'status':'completed','conclusion':'timed_out'}]")));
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

        assertEquals("app", cliente.get("/orgs/org/repos").get(0).path("name").asText());
        assertEquals("app", cliente.get("/orgs/org/repos").get(0).path("name").asText());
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
