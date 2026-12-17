package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.FvDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.FvConfigForm;
import br.com.nord_tool_backend.form.FvIniciosForm;
import br.com.nord_tool_backend.form.FvRegistroForm;
import br.com.nord_tool_backend.form.FvStatusLoteForm;
import br.com.nord_tool_backend.repository.FvRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.ContextoFaseService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FvServiceImplTest {

    private FvRepository repository;
    private AutorizacaoService autorizacao;
    private FvServiceImpl service;
    private final LocalDateTime agora = LocalDateTime.of(2026, 12, 3, 10, 30);

    @BeforeEach
    void preparar() {
        repository = mock(FvRepository.class);
        autorizacao = mock(AutorizacaoService.class);
        ContextoFaseService contexto = mock(ContextoFaseService.class);
        service = new FvServiceImpl(repository, autorizacao, contexto, Clock.fixed(Instant.parse("2026-12-03T13:30:00Z"), ZoneOffset.UTC));
        when(contexto.obraEscolhida()).thenReturn(7L);
        when(repository.torreDaObra(7L, 1L)).thenReturn(true);
    }

    private static UsuarioAutenticado usuario(Map<Modulo, Acao> acessos) {
        return new UsuarioAutenticado(3L, "a@obra.com", "USUARIO", acessos, 0, Instant.now());
    }

    private static FvIniciosForm.Item item(Long torre, String pav, String ciclo) {
        FvIniciosForm.Item i = new FvIniciosForm.Item();
        i.setIdTorre(torre);
        i.setPavimento(pav);
        i.setCiclo(ciclo);
        return i;
    }

    @Test
    void inicioNovoCriaPendenciasEInicioRepetidoNao() {
        when(autorizacao.exigirAutenticado()).thenReturn(usuario(Collections.singletonMap(Modulo.ESCADINHA, Acao.ESCRITA)));
        when(repository.registrarInicio(7L, 1L, "p1", "c1", 3L, agora, true)).thenReturn(2);
        when(repository.registrarInicio(7L, 1L, "p2", "c1", 3L, agora, true)).thenReturn(-1);
        FvIniciosForm f = new FvIniciosForm();
        f.setInicios(List.of(item(1L, "p1", "c1"), item(1L, "p1", "c1"), item(1L, "p2", "c1")));
        FvDto.Inicios r = service.registrarInicios(f);
        assertEquals(1, r.getNovos());
        assertEquals(2, r.getPendencias());
        verify(repository, times(1)).registrarInicio(7L, 1L, "p1", "c1", 3L, agora, true);
        verify(autorizacao, never()).exigir(any(), any());
    }

    @Test
    void inicioExigeAcessoAEscadinhaOuFvsETorreDaObra() {
        when(autorizacao.exigirAutenticado()).thenReturn(usuario(Collections.emptyMap()));
        when(autorizacao.exigir(Modulo.FVS, Acao.LEITURA)).thenThrow(new AcessoNegadoException("sem acesso"));
        FvIniciosForm f = new FvIniciosForm();
        f.setInicios(List.of(item(1L, "p1", "c1")));
        assertThrows(AcessoNegadoException.class, () -> service.registrarInicios(f));
        when(autorizacao.exigirAutenticado()).thenReturn(usuario(Collections.singletonMap(Modulo.FVS, Acao.LEITURA)));
        f.setInicios(List.of(item(99L, "p1", "c1")));
        assertThrows(NaoEncontradoException.class, () -> service.registrarInicios(f));
        verify(repository, never()).registrarInicio(anyLong(), anyLong(), anyString(), anyString(), anyLong(), any(), anyBoolean());
    }

    @Test
    void configuracaoLimpaRepetidosEVaziosESubstituiALista() {
        when(autorizacao.exigir(Modulo.FVS, Acao.ESCRITA)).thenReturn(usuario(Collections.singletonMap(Modulo.FVS, Acao.ESCRITA)));
        FvConfigForm f = new FvConfigForm();
        f.setFvs(Arrays.asList(" FV-01  Armação ", "fv-01 armação", "", null, "FV-02 Fôrma"));
        FvDto.ConfigCiclo c = service.configurar("c1", f);
        assertEquals(List.of("FV-01 Armação", "FV-02 Fôrma"), c.getFvs());
        verify(repository).substituirConfig(7L, "c1", List.of("FV-01 Armação", "FV-02 Fôrma"), 3L, agora);
        assertThrows(EntradaInvalidaException.class, () -> service.configurar("c 1", f));
    }

    @Test
    void statusSegueOLink() {
        assertEquals("PENDENTE_CRIAR", FvServiceImpl.status(null, null));
        assertEquals("PENDENTE_CRIAR", FvServiceImpl.status("pendente_criar", null));
        assertEquals("CANCELADA", FvServiceImpl.status("cancelada", null));
        assertEquals("ABERTA", FvServiceImpl.status("PENDENTE_CRIAR", "https://snag/fv/1"));
        assertEquals("ABERTA", FvServiceImpl.status(" ", "https://snag/fv/1"));
        assertEquals("APROVADA", FvServiceImpl.status("aprovada", "https://snag/fv/1"));
        assertThrows(EntradaInvalidaException.class, () -> FvServiceImpl.status("OK", null));
        assertThrows(EntradaInvalidaException.class, () -> FvServiceImpl.link("snag.com/fv/1"));
        assertEquals("https://app.snag/fv/1", FvServiceImpl.link("  https://app.snag/fv/1 "));
        assertEquals(null, FvServiceImpl.link("   "));
    }

    /** P3-02: sem link, Aberta, Em andamento, Aprovada e Reprovada são recusadas com mensagem; Cancelada passa. */
    @Test
    void statusSemLinkERecusadoComMensagem() {
        for (String s : List.of("ABERTA", "EM_ANDAMENTO", "APROVADA", "REPROVADA")) {
            EntradaInvalidaException e = assertThrows(EntradaInvalidaException.class, () -> FvServiceImpl.status(s, null));
            assertEquals("Cole o link do Snag antes de mudar o status", e.getMessage());
        }
        assertEquals("CANCELADA", FvServiceImpl.status("CANCELADA", null));
    }

    // ---------- apoio dos cenários de registro ----------

    private UsuarioAutenticado escrita() {
        UsuarioAutenticado u = usuario(Collections.singletonMap(Modulo.FVS, Acao.ESCRITA));
        when(autorizacao.exigir(Modulo.FVS, Acao.ESCRITA)).thenReturn(u);
        return u;
    }

    private static FvDto.Registro registro(Long id, String nome, String status, String link, boolean automatica, Long origem) {
        FvDto.Registro r = new FvDto.Registro();
        r.setId(id);
        r.setIdTorre(1L);
        r.setCdPavimento("p1");
        r.setCdCiclo("c1");
        r.setNmFv(nome);
        r.setCdStatus(status);
        r.setTxLink(link);
        r.setAutomatica(automatica);
        r.setIdFvOrigem(origem);
        return r;
    }

    private void existe(FvDto.Registro r) {
        when(repository.registros(7L, r.getId())).thenReturn(List.of(r));
    }

    private static FvRegistroForm form(String nome, String link, String status, String motivo) {
        FvRegistroForm f = new FvRegistroForm();
        f.setNome(nome);
        f.setLink(link);
        f.setStatus(status);
        f.setMotivo(motivo);
        return f;
    }

    // ---------- leituras ----------

    @Test
    void leiturasExigemLeituraEUsamAObraEscolhida() {
        when(repository.config(7L)).thenReturn(Map.of("c1", List.of("FV-01")));
        List<FvDto.ConfigCiclo> cfg = service.config();
        assertEquals("c1", cfg.get(0).getCdCiclo());
        assertEquals(List.of("FV-01"), cfg.get(0).getFvs());
        FvDto.Inicio i = new FvDto.Inicio();
        when(repository.inicios(7L)).thenReturn(List.of(i));
        assertEquals(List.of(i), service.inicios());
        FvDto.Registro r = registro(1L, "FV-01", "ABERTA", "https://x", true, null);
        when(repository.registros(7L, null)).thenReturn(List.of(r));
        assertEquals(List.of(r), service.registros());
        verify(autorizacao, times(3)).exigir(Modulo.FVS, Acao.LEITURA);
    }

    // ---------- P3-03: início sem pendências ----------

    @Test
    void inicioSemPendenciasExigeEscritaEGravaSemGerar() {
        escrita();
        when(repository.registrarInicio(7L, 1L, "p1", "c1", 3L, agora, false)).thenReturn(0);
        FvIniciosForm f = new FvIniciosForm();
        f.setGerarPendencias(false);
        f.setInicios(List.of(item(1L, "p1", "c1")));
        FvDto.Inicios r = service.registrarInicios(f);
        assertEquals(1, r.getNovos());
        assertEquals(0, r.getPendencias());
        verify(autorizacao, never()).exigirAutenticado();
        verify(repository).registrarInicio(7L, 1L, "p1", "c1", 3L, agora, false);
    }

    @Test
    void inicioSemPendenciasSemEscritaERecusado() {
        when(autorizacao.exigir(Modulo.FVS, Acao.ESCRITA)).thenThrow(new AcessoNegadoException("sem acesso"));
        FvIniciosForm f = new FvIniciosForm();
        f.setGerarPendencias(false);
        f.setInicios(List.of(item(1L, "p1", "c1")));
        assertThrows(AcessoNegadoException.class, () -> service.registrarInicios(f));
        verify(repository, never()).registrarInicio(anyLong(), anyLong(), anyString(), anyString(), anyLong(), any(), anyBoolean());
    }

    // ---------- cadastro e alteração com histórico (P3-07) ----------

    @Test
    void cadastrarGravaAFvEALinhaDeCriacao() {
        escrita();
        when(repository.nomeEmUso(1L, "p1", "c1", "FV-09 Extra", null)).thenReturn(false);
        when(repository.inserir(7L, 1L, "p1", "c1", "FV-09 Extra", "https://snag/9", "ABERTA", null, 3L, agora)).thenReturn(9L);
        existe(registro(9L, "FV-09 Extra", "ABERTA", "https://snag/9", false, null));
        FvRegistroForm f = form(" FV-09  Extra ", "https://snag/9", null, null);
        f.setIdTorre(1L);
        f.setPavimento("p1");
        f.setCiclo("c1");
        assertEquals(9L, service.cadastrar(f).getId());
        verify(repository).registrarEvento(9L, "CRIACAO", null, "ABERTA", "https://snag/9", null, 3L, agora);
    }

    @Test
    void cadastrarRecusaDadosIncompletosTorreDeOutraObraENomeRepetido() {
        escrita();
        FvRegistroForm f = form("FV-01", null, null, null);
        assertThrows(EntradaInvalidaException.class, () -> service.cadastrar(f));
        f.setIdTorre(99L);
        f.setPavimento("p1");
        f.setCiclo("c1");
        assertThrows(NaoEncontradoException.class, () -> service.cadastrar(f));
        f.setIdTorre(1L);
        when(repository.nomeEmUso(1L, "p1", "c1", "FV-01", null)).thenReturn(true);
        assertThrows(EntradaInvalidaException.class, () -> service.cadastrar(f));
        verify(repository, never()).inserir(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void colarOLinkAbreAFvEGravaOHistorico() {
        escrita();
        existe(registro(5L, "FV-01", "PENDENTE_CRIAR", null, true, null));
        service.alterar(5L, form("FV-01", "https://snag/5", "PENDENTE_CRIAR", null));
        verify(repository).alterar(7L, 5L, "FV-01", "https://snag/5", "ABERTA", 3L, agora);
        verify(repository).registrarEvento(5L, "STATUS", "PENDENTE_CRIAR", "ABERTA", "https://snag/5", null, 3L, agora);
    }

    @Test
    void trocarSoOLinkViraLinhaDeLinkETrocarSoONomeNaoEntraNoHistorico() {
        escrita();
        existe(registro(5L, "FV-01", "ABERTA", "https://snag/5", true, null));
        service.alterar(5L, form("FV-01", "https://snag/55", "ABERTA", null));
        verify(repository).registrarEvento(5L, "LINK", "ABERTA", "ABERTA", "https://snag/55", null, 3L, agora);
        service.alterar(5L, form("FV-01 Fôrma", "https://snag/5", "ABERTA", null));
        verify(repository, times(1)).registrarEvento(eq(5L), anyString(), any(), anyString(), any(), any(), anyLong(), any());
    }

    @Test
    void alterarRecusaNomeRepetidoEStatusSemLink() {
        escrita();
        existe(registro(5L, "FV-01", "PENDENTE_CRIAR", null, true, null));
        when(repository.nomeEmUso(1L, "p1", "c1", "FV-02", 5L)).thenReturn(true);
        assertThrows(EntradaInvalidaException.class, () -> service.alterar(5L, form("FV-02", null, null, null)));
        EntradaInvalidaException e = assertThrows(EntradaInvalidaException.class, () -> service.alterar(5L, form("FV-01", null, "APROVADA", null)));
        assertEquals("Cole o link do Snag antes de mudar o status", e.getMessage());
        verify(repository, never()).alterar(any(), any(), any(), any(), any(), any(), any());
    }

    /** P3-06: cancelar pede o motivo, que fica no histórico. */
    @Test
    void cancelarPedeMotivoEGuardaNoHistorico() {
        escrita();
        existe(registro(5L, "FV-01", "PENDENTE_CRIAR", null, true, null));
        assertThrows(EntradaInvalidaException.class, () -> service.alterar(5L, form("FV-01", null, "CANCELADA", "  ")));
        verify(repository, never()).alterar(any(), any(), any(), any(), any(), any(), any());
        service.alterar(5L, form("FV-01", null, "CANCELADA", "Laje refeita, FV não se aplica"));
        verify(repository).registrarEvento(5L, "STATUS", "PENDENTE_CRIAR", "CANCELADA", null, "Laje refeita, FV não se aplica", 3L, agora);
    }

    // ---------- P3-06: excluir ----------

    @Test
    void fvAutomaticaNaoEExcluidaPorQuemSoTemEscrita() {
        escrita();
        existe(registro(5L, "FV-01", "PENDENTE_CRIAR", null, true, null));
        EntradaInvalidaException e = assertThrows(EntradaInvalidaException.class, () -> service.excluir(5L));
        assertTrue(e.getMessage().contains("Cancelar"));
        verify(repository, never()).excluir(anyLong(), anyLong());
    }

    @Test
    void adminDoModuloExcluiAutomaticaEEscritaExcluiManual() {
        when(autorizacao.exigir(Modulo.FVS, Acao.ESCRITA)).thenReturn(usuario(Collections.singletonMap(Modulo.FVS, Acao.ADMIN)));
        existe(registro(5L, "FV-01", "PENDENTE_CRIAR", null, true, null));
        when(repository.excluir(7L, 5L)).thenReturn(1);
        service.excluir(5L);
        escrita();
        existe(registro(6L, "FV-02", "ABERTA", "https://x", false, null));
        when(repository.excluir(7L, 6L)).thenReturn(0);
        assertThrows(NaoEncontradoException.class, () -> service.excluir(6L));
        verify(repository).excluir(7L, 5L);
        verify(repository).excluir(7L, 6L);
    }

    // ---------- P3-07: histórico ----------

    @Test
    void historicoDaFvDaObra() {
        existe(registro(5L, "FV-01", "ABERTA", "https://x", true, null));
        FvDto.Evento ev = new FvDto.Evento();
        ev.setCdEvento("CRIACAO");
        when(repository.historico(7L, 5L)).thenReturn(List.of(ev));
        assertEquals(List.of(ev), service.historico(5L));
        when(repository.registros(7L, 8L)).thenReturn(List.of());
        assertThrows(NaoEncontradoException.class, () -> service.historico(8L));
        verify(repository, never()).historico(7L, 8L);
    }

    // ---------- P3-08: reinspeção ----------

    @Test
    void reinspecaoDeReprovadaCriaPendenteLigadaAOriginal() {
        escrita();
        existe(registro(5L, "FV-02 Armação", "REPROVADA", "https://snag/5", true, null));
        when(repository.statusDasReinspecoes(7L, 5L)).thenReturn(List.of());
        when(repository.inserir(7L, 1L, "p1", "c1", "FV-02 Armação (reinspeção 1)", null, "PENDENTE_CRIAR", 5L, 3L, agora)).thenReturn(10L);
        existe(registro(10L, "FV-02 Armação (reinspeção 1)", "PENDENTE_CRIAR", null, false, 5L));
        FvDto.Registro r = service.abrirReinspecao(5L);
        assertEquals(5L, r.getIdFvOrigem());
        verify(repository).registrarEvento(10L, "CRIACAO", null, "PENDENTE_CRIAR", null, "Reinspeção de FV-02 Armação", 3L, agora);
        verify(repository).registrarEvento(5L, "REINSPECAO", "REPROVADA", "REPROVADA", "https://snag/5", "FV-02 Armação (reinspeção 1)", 3L, agora);
    }

    @Test
    void reinspecaoDeReinspecaoApontaParaAOriginalENumeraEmSequencia() {
        escrita();
        existe(registro(5L, "FV-02", "APROVADA", "https://snag/5", true, null));
        existe(registro(10L, "FV-02 (reinspeção 1)", "REPROVADA", "https://snag/10", false, 5L));
        when(repository.statusDasReinspecoes(7L, 5L)).thenReturn(List.of("REPROVADA"));
        when(repository.nomeEmUso(1L, "p1", "c1", "FV-02 (reinspeção 2)", null)).thenReturn(true);
        when(repository.inserir(7L, 1L, "p1", "c1", "FV-02 (reinspeção 3)", null, "PENDENTE_CRIAR", 5L, 3L, agora)).thenReturn(11L);
        existe(registro(11L, "FV-02 (reinspeção 3)", "PENDENTE_CRIAR", null, false, 5L));
        assertEquals("FV-02 (reinspeção 3)", service.abrirReinspecao(10L).getNmFv());
    }

    @Test
    void reinspecaoSoDeReprovadaESemOutraEmAberto() {
        escrita();
        existe(registro(5L, "FV-02", "APROVADA", "https://snag/5", true, null));
        assertThrows(EntradaInvalidaException.class, () -> service.abrirReinspecao(5L));
        existe(registro(6L, "FV-03", "REPROVADA", "https://snag/6", true, null));
        when(repository.statusDasReinspecoes(7L, 6L)).thenReturn(List.of("PENDENTE_CRIAR"));
        assertThrows(EntradaInvalidaException.class, () -> service.abrirReinspecao(6L));
        verify(repository, never()).inserir(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void nomeDaReinspecaoCabeEm150Caracteres() {
        String longo = "F".repeat(150);
        String nome = FvServiceImpl.nomeReinspecao(longo, 2);
        assertEquals(150, nome.length());
        assertTrue(nome.endsWith(" (reinspeção 2)"));
        assertEquals("FV (reinspeção 1)", FvServiceImpl.nomeReinspecao("FV", 1));
    }

    // ---------- P3-12: status em lote ----------

    private static FvStatusLoteForm lote(String status, String motivo, Long... ids) {
        FvStatusLoteForm f = new FvStatusLoteForm();
        f.setIds(Arrays.asList(ids));
        f.setStatus(status);
        f.setMotivo(motivo);
        return f;
    }

    @Test
    void loteAprovaAsComLinkEDeixaDeForaAsSemLinkEAsDeOutraObra() {
        escrita();
        when(repository.registros(7L, null)).thenReturn(List.of(
                registro(1L, "FV-01", "ABERTA", "https://snag/1", true, null),
                registro(2L, "FV-02", "PENDENTE_CRIAR", null, true, null),
                registro(3L, "FV-03", "APROVADA", "https://snag/3", true, null)));
        FvDto.StatusEmLote r = service.alterarStatus(lote("aprovada", null, 1L, 2L, 3L, 99L, 1L));
        assertEquals(List.of(1L, 3L), r.getAtualizadas());
        assertEquals(2, r.getRecusadas().size());
        assertEquals("FV-02", r.getRecusadas().get(0).getNmFv());
        assertEquals("Cole o link do Snag antes de mudar o status", r.getRecusadas().get(0).getMotivo());
        assertEquals(99L, r.getRecusadas().get(1).getId());
        verify(repository).alterar(7L, 1L, "FV-01", "https://snag/1", "APROVADA", 3L, agora);
        verify(repository).registrarEvento(1L, "STATUS", "ABERTA", "APROVADA", "https://snag/1", null, 3L, agora);
        verify(repository, never()).alterar(eq(7L), eq(3L), any(), any(), any(), any(), any());
    }

    @Test
    void loteCancelaSemLinkComMotivoERecusaStatusInvalidoOuSemMotivo() {
        escrita();
        when(repository.registros(7L, null)).thenReturn(List.of(registro(2L, "FV-02", "PENDENTE_CRIAR", null, true, null)));
        assertThrows(EntradaInvalidaException.class, () -> service.alterarStatus(lote("OK", null, 2L)));
        assertThrows(EntradaInvalidaException.class, () -> service.alterarStatus(lote("CANCELADA", " ", 2L)));
        FvDto.StatusEmLote r = service.alterarStatus(lote("CANCELADA", "Pavimento refeito", 2L));
        assertEquals(List.of(2L), r.getAtualizadas());
        verify(repository).registrarEvento(eq(2L), eq("STATUS"), eq("PENDENTE_CRIAR"), eq("CANCELADA"), isNull(), eq("Pavimento refeito"), eq(3L), eq(agora));
    }
}
