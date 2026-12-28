package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.LimiteRequisicoesException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.MarketingIaForm;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.MarketingIaService;
import br.com.nord_tool_backend.service.marketing.ComfyCliente;
import br.com.nord_tool_backend.service.marketing.ReceitaIa;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MarketingIaServiceImplTest {
    private final AutorizacaoService auth = mock(AutorizacaoService.class);
    private final UsuarioAutenticado pessoa = mock(UsuarioAutenticado.class);
    private final ComfyCliente comfy = mock(ComfyCliente.class);
    private final ObjectMapper json = new JsonMapper();
    private final RelogioAjustavel relogio = new RelogioAjustavel(Instant.parse("2026-12-28T20:00:00Z"));
    private MarketingIaServiceImpl servico;

    @BeforeEach
    void preparar() {
        when(auth.exigir(Modulo.MARKETING, Acao.ESCRITA)).thenReturn(pessoa);
        when(auth.exigir(Modulo.MARKETING, Acao.LEITURA)).thenReturn(pessoa);
        when(pessoa.getId()).thenReturn(7L);
        when(comfy.configurado()).thenReturn(true);
        when(comfy.enviar(any())).thenReturn("p-1", "p-2", "p-3", "p-4", "p-5", "p-6", "p-7");
        servico = new MarketingIaServiceImpl(auth, comfy, json, true, relogio, new Random(3));
    }

    private static MarketingIaForm form(String receita, String prompt) {
        MarketingIaForm f = new MarketingIaForm();
        f.setReceita(receita);
        f.setPrompt(prompt);
        return f;
    }

    private JsonNode historico(String texto) {
        return json.readTree(texto);
    }

    @Test
    void estudioListaReceitasComLicencaEMarcaANaoComercial() {
        MarketingIaService.Estudio e = servico.estudio();
        assertTrue(e.habilitado());
        assertEquals(ReceitaIa.values().length, e.receitas().size());
        MarketingIaService.Receita nove = e.receitas().stream().filter(r -> r.id().equals("imagem-flux2-klein-9b")).findFirst().orElseThrow();
        assertTrue(nove.bloqueada());
        assertEquals("NAO_COMERCIAL", nove.usoComercial());
        assertTrue(e.receitas().stream().filter(r -> !r.bloqueada()).allMatch(r -> !"NAO_COMERCIAL".equals(r.usoComercial())));
    }

    @Test
    void estudioDesligadoSemFlagOuSemServidor() {
        MarketingIaServiceImpl desligado = new MarketingIaServiceImpl(auth, comfy, json, false, relogio, new Random(1));
        assertFalse(desligado.estudio().habilitado());
        NegocioException e = assertThrows(NegocioException.class, () -> desligado.gerar(form("imagem-design", "Cartaz do NordTool")));
        assertEquals("ESTUDIO_IA_DESLIGADO", e.getCdErro());
        when(comfy.configurado()).thenReturn(false);
        assertFalse(servico.estudio().habilitado());
        verify(comfy, never()).enviar(any());
    }

    @Test
    void gerarMontaOWorkflowComTextoSementeETamanhoVertical() {
        MarketingIaForm f = form("imagem-flux2-klein-4b", "  Canteiro de obras ao amanhecer,\n com o app no celular  ");
        f.setSemente(42L);
        MarketingIaService.Geracao g = servico.gerar(f);
        ArgumentCaptor<JsonNode> wf = ArgumentCaptor.forClass(JsonNode.class);
        verify(comfy).enviar(wf.capture());
        JsonNode w = wf.getValue();
        assertEquals("Canteiro de obras ao amanhecer, com o app no celular", w.path("74").path("inputs").path("text").asString());
        assertEquals(42L, w.path("73").path("inputs").path("noise_seed").asLong());
        assertEquals(864, w.path("62").path("inputs").path("width").asInt());
        assertEquals(1536, w.path("66").path("inputs").path("height").asInt());
        assertEquals("NA_FILA", g.estado());
        assertEquals("IMAGEM", g.tipo());
        assertEquals(0, g.arquivos());
    }

    @Test
    void gerarVideoQuadradoNoLtxESementeSorteada() {
        MarketingIaForm f = form("video-ltx25", "Drone passando sobre um prédio em obra");
        f.setFormato("QUADRADO");
        servico.gerar(f);
        ArgumentCaptor<JsonNode> wf = ArgumentCaptor.forClass(JsonNode.class);
        verify(comfy).enviar(wf.capture());
        JsonNode w = wf.getValue();
        assertEquals("Drone passando sobre um prédio em obra", w.path("900").path("inputs").path("string_a").asString());
        assertEquals(512, w.path("356").path("inputs").path("width").asInt());
        long semente = w.path("338").path("inputs").path("noise_seed").asLong();
        assertTrue(semente >= 0 && semente <= 2_147_483_647L);
    }

    @Test
    void todasAsReceitasLiberadasCasamComOWorkflow() {
        for (ReceitaIa r : ReceitaIa.values()) {
            if (r.bloqueada()) continue;
            JsonNode w = servico.montar(r, "teste", true, 1L);
            assertEquals(1L, w.path(r.getSemente().get(0).split("\\.")[0]).path("inputs").path(r.getSemente().get(0).split("\\.")[1]).asLong(), r.getId());
        }
    }

    @Test
    void recusaModeloNaoComercialDesconhecidoEPromptCurto() {
        NegocioException nc = assertThrows(NegocioException.class, () -> servico.gerar(form("imagem-flux2-klein-9b", "Cartaz")));
        assertEquals("MODELO_NAO_COMERCIAL", nc.getCdErro());
        assertThrows(EntradaInvalidaException.class, () -> servico.gerar(form("outro", "Cartaz")));
        assertThrows(EntradaInvalidaException.class, () -> servico.gerar(form("imagem-design", "  a ")));
        assertThrows(EntradaInvalidaException.class, () -> servico.gerar(form("imagem-design", null)));
        verify(comfy, never()).enviar(any());
    }

    @Test
    void limitaDuasAtivasPorPessoaESeisNoTotal() {
        servico.gerar(form("imagem-design", "Peça um"));
        servico.gerar(form("imagem-design", "Peça dois"));
        assertThrows(LimiteRequisicoesException.class, () -> servico.gerar(form("imagem-design", "Peça três")));
        for (long outra = 8; outra < 10; outra++) {
            when(pessoa.getId()).thenReturn(outra);
            servico.gerar(form("imagem-design", "Peça a"));
            servico.gerar(form("imagem-design", "Peça b"));
        }
        when(pessoa.getId()).thenReturn(10L);
        assertThrows(LimiteRequisicoesException.class, () -> servico.gerar(form("imagem-design", "Peça c")));
    }

    @Test
    void acompanhaAteFicarProntoEBaixaOArquivo() {
        MarketingIaService.Geracao g = servico.gerar(form("imagem-design", "Cartaz da Caixinha"));
        when(comfy.historico("p-1")).thenReturn(Optional.empty());
        assertEquals("NA_FILA", servico.geracoes().get(0).estado());
        when(comfy.historico("p-1")).thenReturn(Optional.of(historico(
                "{\"status\":{\"status_str\":\"success\",\"completed\":true},\"outputs\":{\"84\":{\"images\":["
                        + "{\"filename\":\"ComfyUI_0001.png\",\"subfolder\":\"\",\"type\":\"output\"},"
                        + "{\"filename\":\"temp.png\",\"subfolder\":\"\",\"type\":\"temp\"}],\"animated\":[false]}}}")));
        MarketingIaService.Geracao pronta = servico.geracoes().get(0);
        assertEquals("PRONTO", pronta.estado());
        assertEquals(1, pronta.arquivos());
        when(comfy.baixar("ComfyUI_0001.png", "", "output")).thenReturn(new byte[] {1, 2, 3});
        MarketingIaService.Arquivo a = servico.arquivo(g.id(), 0);
        assertEquals("image/png", a.tipo());
        assertArrayEquals(new byte[] {1, 2, 3}, a.dados());
        assertTrue(a.nome().startsWith("NordTool-IA-") && a.nome().endsWith("-1.png"));
        servico.geracoes();
        verify(comfy, times(2)).historico("p-1");
        assertThrows(NaoEncontradoException.class, () -> servico.arquivo(g.id(), 1));
    }

    @Test
    void outraPessoaNaoVeNemBaixa() {
        MarketingIaService.Geracao g = servico.gerar(form("imagem-design", "Cartaz da Caixinha"));
        when(pessoa.getId()).thenReturn(99L);
        assertTrue(servico.geracoes().isEmpty());
        assertThrows(NaoEncontradoException.class, () -> servico.arquivo(g.id(), 0));
        assertThrows(NaoEncontradoException.class, () -> servico.arquivo("nao-existe", 0));
    }

    @Test
    void falhaPorErroDoServidorSemArquivoOuPrazo() {
        servico.gerar(form("imagem-design", "Peça um"));
        servico.gerar(form("imagem-design", "Peça dois"));
        when(comfy.historico("p-1")).thenReturn(Optional.of(historico("{\"status\":{\"status_str\":\"error\"},\"outputs\":{}}")));
        when(comfy.historico("p-2")).thenReturn(Optional.of(historico("{\"status\":{\"status_str\":\"success\",\"completed\":true},\"outputs\":{}}")));
        List<MarketingIaService.Geracao> lista = servico.geracoes();
        assertTrue(lista.stream().allMatch(g -> "FALHOU".equals(g.estado()) && g.aviso() != null));

        servico.gerar(form("imagem-design", "Peça três"));
        when(comfy.historico("p-3")).thenReturn(Optional.empty());
        relogio.avancar(3 * 3600);
        MarketingIaService.Geracao vencida = servico.geracoes().get(0);
        assertEquals("FALHOU", vencida.estado());
        relogio.avancar(25 * 3600);
        assertTrue(servico.geracoes().isEmpty());
    }

    @Test
    void servidorForaDoArViraAvisoSemPerderAGeracao() {
        servico.gerar(form("imagem-design", "Peça um"));
        when(comfy.historico("p-1")).thenThrow(new NegocioException("ESTUDIO_IA_FORA_DO_AR", "fora"));
        MarketingIaService.Geracao g = servico.geracoes().get(0);
        assertEquals("NA_FILA", g.estado());
        assertEquals("fora", g.aviso());
    }

    @Test
    void guardaNoMaximoVinteFinalizadasPorPessoa() {
        when(comfy.historico(any())).thenReturn(Optional.of(historico("{\"status\":{\"status_str\":\"error\"},\"outputs\":{}}")));
        when(comfy.enviar(any())).thenAnswer(i -> "p-" + System.nanoTime());
        for (int i = 0; i < 23; i++) {
            servico.gerar(form("imagem-design", "Peça " + i));
            relogio.avancar(1);
            servico.geracoes();
        }
        assertTrue(servico.geracoes().size() <= MarketingIaServiceImpl.GUARDADAS_POR_PESSOA + 1);
    }

    @Test
    void arquivoComExtensaoDesconhecidaNaoSai() {
        MarketingIaService.Geracao g = servico.gerar(form("imagem-design", "Peça um"));
        when(comfy.historico("p-1")).thenReturn(Optional.of(historico(
                "{\"status\":{\"completed\":true},\"outputs\":{\"9\":{\"images\":[{\"filename\":\"x.exe\",\"subfolder\":\"a\"}]}}}")));
        assertEquals("PRONTO", servico.geracoes().get(0).estado());
        assertThrows(NaoEncontradoException.class, () -> servico.arquivo(g.id(), 0));
        verify(comfy, never()).baixar(any(), any(), any());
    }

    /** Relógio que o teste avança. */
    private static final class RelogioAjustavel extends Clock {
        private Instant agora;

        RelogioAjustavel(Instant inicio) { this.agora = inicio; }

        void avancar(long segundos) { agora = agora.plusSeconds(segundos); }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return agora; }
    }
}
