package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.LugiaOrquestracaoService;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import br.com.nord_tool_backend.controller.read.LugiaOrquestracaoReadController;
import br.com.nord_tool_backend.controller.write.LugiaOrquestracaoController;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LugiaOrquestracaoServiceImplTest {
    @TempDir Path pasta;
    private final AutorizacaoService auth = mock(AutorizacaoService.class);
    private final UsuarioAutenticado user = mock(UsuarioAutenticado.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-04T19:00:00Z"), ZoneOffset.UTC);
    private final JsonMapper json = JsonMapper.builder()
            .findAndAddModules()
            .build();
    private LugiaOrquestracaoService servico;

    @BeforeEach void iniciar() {
        when(auth.exigir(Modulo.LUGIA, Acao.ADMIN)).thenReturn(user);
        when(user.getId()).thenReturn(17L);
        servico = iniciar(clock);
    }

    private LugiaOrquestracaoService iniciar(Clock c) {
        return new LugiaOrquestracaoServiceImpl(pasta.toString(), json, auth, c);
    }

    @Test void aprovaDistribuiEConsolidaQuatroEtapasComPersistencia() throws Exception {
        assertTrue(servico.listar().isEmpty());
        List<String> ai = List.of("codex","claude","gemini","opencode");
        String id = servico.criar("Revise o fluxo do Estúdio", ai).getId();
        assertNull(servico.reservar("codex"));
        assertTrue(servico.aprovar(id).isAprovado());
        servico = iniciar(clock);
        for (String provedor : ai) {
            var trabalho = servico.reservar(provedor);
            assertEquals(id, trabalho.getId());
            assertNull(servico.reservar(provedor));
            assertThrows(EntradaInvalidaException.class, () -> servico.concluir(id, provedor,
                    "00000000-0000-0000-0000-000000000001", "CONCLUIDA", "errado"));
            servico.concluir(id, provedor, trabalho.getReserva(), "CONCLUIDA", "Resposta em análise");
        }
        var p = servico.listar().get(0);
        assertEquals(4, p.getEtapas().size());
        assertTrue(p.getEtapas().stream().allMatch(e -> "CONCLUIDA".equals(e.getEstado())));
        assertFalse(json.writeValueAsString(p).contains("segredo"));
    }

    @Test void isolamentoDoDonoCancelamentoEValidadeDaReserva() throws Exception {
        String id = servico.criar("Revise só este fluxo", List.of("codex","claude")).getId();
        servico.aprovar(id);
        var job = servico.reservar("codex");
        when(user.getId()).thenReturn(18L);
        assertTrue(servico.listar().isEmpty());
        assertThrows(NaoEncontradoException.class, () -> servico.aprovar(id));
        when(user.getId()).thenReturn(17L);
        assertTrue(servico.cancelar(id).isCancelado());
        assertNull(servico.reservar("claude"));
        assertThrows(EntradaInvalidaException.class, () -> servico.aprovar(id));
        servico = iniciar(Clock.offset(clock, Duration.ofMinutes(13)));
        assertEquals("INDETERMINADA", servico.listar().get(0).getEtapas().get(0).getEstado());
        assertThrows(EntradaInvalidaException.class, () -> servico.concluir(id, "codex", job.getReserva(), "CONCLUIDA", "atrasado"));
        assertNull(servico.reservar("codex"));
    }

    @Test void retornaPropostaMultilinhaAoCartaoCertoAposReinicio() throws Exception {
        final String base = "/api/v1/nord-tool/lugia/orquestracao";
        var web = standaloneSetup(new LugiaOrquestracaoController(servico))
                .setMessageConverters(new JacksonJsonHttpMessageConverter(json)).build();
        final String marcador = "[manutencao:meta-publica-v1]";
        String novo = json.writeValueAsString(Map.of("tarefa", marcador, "provedores", List.of("codex")));
        var criacao = web.perform(post(base).contentType(MediaType.APPLICATION_JSON).content(novo))
                .andExpect(status().isCreated()).andReturn();
        String id = json.readTree(criacao.getResponse().getContentAsByteArray()).path("body").path("id").asString();
        assertFalse(id.isBlank());
        String pedidoReserva = json.writeValueAsString(Map.of("provedor", "codex"));
        web.perform(post(base + "/executor/reservar").contentType(MediaType.APPLICATION_JSON).content(pedidoReserva))
                .andExpect(status().isOk()).andExpect(jsonPath("$.body").doesNotExist());
        web.perform(put(base + "/" + id + "/aprovar")).andExpect(status().isOk())
                .andExpect(jsonPath("$.body.aprovado").value(true));
        var executavel = web.perform(post(base + "/executor/reservar").contentType(MediaType.APPLICATION_JSON)
                        .content(pedidoReserva)).andExpect(status().isOk())
                .andExpect(jsonPath("$.body.id").value(id)).andExpect(jsonPath("$.body.tarefa").value(marcador))
                .andReturn();
        String reserva = json.readTree(executavel.getResponse().getContentAsByteArray()).path("body").path("reserva").asString();
        String diff = String.join("\n", "Proposta para revisão.", "diff --git a/index.html b/index.html",
                "--- a/index.html", "+++ b/index.html", "@@ -7 +7 @@",
                "-Descrição antiga", "+Organize obras, rotina e projetos com o NordTool.");
        String fim = json.writeValueAsString(Map.of("provedor", "codex", "reserva", reserva,
                "estado", "CONCLUIDA", "resultado", diff));
        web.perform(put(base + "/" + id + "/executor/concluir").contentType(MediaType.APPLICATION_JSON).content(fim))
                .andExpect(status().isNoContent());

        servico = iniciar(clock);
        var aposReinicio = standaloneSetup(new LugiaOrquestracaoController(servico), new LugiaOrquestracaoReadController(servico))
                .setMessageConverters(new JacksonJsonHttpMessageConverter(json)).build();
        aposReinicio.perform(get(base)).andExpect(status().isOk())
                .andExpect(jsonPath("$.body[0].id").value(id))
                .andExpect(jsonPath("$.body[0].etapas[0].resultado").value(diff));
        when(user.getId()).thenReturn(18L);
        aposReinicio.perform(get(base)).andExpect(status().isOk())
                .andExpect(jsonPath("$.body").isEmpty());
    }


    @Test void recusaCamposInvalidosEControlaVolume() throws Exception {
        assertThrows(EntradaInvalidaException.class, () -> servico.criar("", List.of("codex")));
        assertThrows(EntradaInvalidaException.class, () -> servico.criar("Análise", List.of("shell")));
        assertThrows(EntradaInvalidaException.class, () -> servico.reservar("shell"));
        assertThrows(NaoEncontradoException.class, () -> servico.aprovar("../../fora"));
        for (int i = 0; i < 12; i++) servico.criar("Análise "+i, List.of("codex"));
        assertThrows(EntradaInvalidaException.class, () -> servico.criar("Fila cheia", List.of("codex")));
    }
}
