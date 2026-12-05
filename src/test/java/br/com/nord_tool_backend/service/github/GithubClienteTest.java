package br.com.nord_tool_backend.service.github;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GithubClienteTest {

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
