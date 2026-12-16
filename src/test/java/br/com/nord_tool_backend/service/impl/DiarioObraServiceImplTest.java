package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.DiarioObraDto;
import br.com.nord_tool_backend.dto.DiarioObraEventoDto;
import br.com.nord_tool_backend.dto.DiarioObraFotoDto;
import br.com.nord_tool_backend.dto.ObraSemDiarioDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.DiarioObraForm;
import br.com.nord_tool_backend.form.DiarioObraOrdemForm;
import br.com.nord_tool_backend.form.DiarioObraReaberturaForm;
import br.com.nord_tool_backend.repository.DiarioObraRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AcessoService;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.ContextoFaseService;
import br.com.nord_tool_backend.service.NotificacaoService;
import br.com.nord_tool_backend.storage.ArmazenamentoService;
import br.com.nord_tool_backend.storage.ArquivoDownload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DiarioObraServiceImplTest {

    private static final Long OBRA = 3L;
    private static final Long EU = 7L;
    /** 2026-12-03 01:00 UTC = 2026-12-02 22:00 em São Paulo. */
    private static final Clock RELOGIO = Clock.fixed(Instant.parse("2026-12-03T01:00:00Z"), ZoneOffset.UTC);
    private static final byte[] PDF = "%PDF-1.7 teste".getBytes(StandardCharsets.US_ASCII);

    private DiarioObraRepository repository;
    private AutorizacaoService autorizacao;
    private ArmazenamentoService armazenamento;
    private AcessoService acessos;
    private NotificacaoService notificacoes;
    private UsuarioAutenticado eu;
    private DiarioObraServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(DiarioObraRepository.class);
        autorizacao = mock(AutorizacaoService.class);
        armazenamento = mock(ArmazenamentoService.class);
        ContextoFaseService contexto = mock(ContextoFaseService.class);
        when(contexto.obraEscolhida()).thenReturn(OBRA);
        acessos = mock(AcessoService.class);
        notificacoes = mock(NotificacaoService.class);
        eu = mock(UsuarioAutenticado.class);
        when(eu.getId()).thenReturn(EU);
        when(eu.acao(Modulo.DIARIO_OBRA)).thenReturn(Acao.ESCRITA);
        when(autorizacao.exigir(any(Modulo.class), any(Acao.class))).thenReturn(eu);
        service = new DiarioObraServiceImpl(repository, autorizacao, contexto, armazenamento, acessos, notificacoes, RELOGIO);
    }

    private static DiarioObraDto dia(Long id, String status, int fotos, Long criador) {
        DiarioObraDto d = new DiarioObraDto();
        d.setId(id);
        d.setIdObra(OBRA);
        d.setCdStatus(status);
        d.setQtFotos(fotos);
        d.setIdUsuarioCriacao(criador);
        return d;
    }

    @Test
    void semDataAbreOHojeDeSaoPauloEReaproveitaODiaExistente() {
        when(repository.doDia(OBRA, LocalDate.of(2026, 12, 2))).thenReturn(Optional.of(10L));
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "ABERTO", 0, EU)));
        assertEquals(10L, service.abrirDia(new DiarioObraForm()).getId());
        verify(repository, never()).inserir(any(), any(), any(), any());
    }

    @Test
    void diaFuturoERecusado() {
        DiarioObraForm f = new DiarioObraForm();
        f.setDtDia(LocalDate.of(2026, 12, 3));
        assertThrows(EntradaInvalidaException.class, () -> service.abrirDia(f));
    }

    @Test
    void criaODiaQuandoNaoExisteEGravaAAbertura() {
        when(repository.doDia(eq(OBRA), any())).thenReturn(Optional.empty());
        when(repository.inserir(OBRA, LocalDate.of(2026, 12, 1), null, EU)).thenReturn(Optional.of(11L));
        when(repository.buscar(OBRA, 11L)).thenReturn(Optional.of(dia(11L, "ABERTO", 0, EU)));
        DiarioObraForm f = new DiarioObraForm();
        f.setDtDia(LocalDate.of(2026, 12, 1));
        assertEquals(11L, service.abrirDia(f).getId());
        verify(repository).inserirEvento(11L, "ABERTO", EU, null, null);
    }

    @Test
    void quandoOutraPessoaCriaOMesmoDiaJuntoReaproveitaSemGravarAbertura() {
        when(repository.doDia(OBRA, LocalDate.of(2026, 12, 2))).thenReturn(Optional.empty(), Optional.of(12L));
        when(repository.inserir(any(), any(), any(), any())).thenReturn(Optional.empty());
        when(repository.buscar(OBRA, 12L)).thenReturn(Optional.of(dia(12L, "ABERTO", 0, 8L)));
        assertEquals(12L, service.abrirDia(new DiarioObraForm()).getId());
        verify(repository, never()).inserirEvento(any(), any(), any(), any(), any());
    }

    @Test
    void escritaAbreAteSeteDiasParaTrasEAdminAbreQualquerData() {
        when(repository.doDia(eq(OBRA), any())).thenReturn(Optional.empty());
        DiarioObraForm f = new DiarioObraForm();
        // hoje em São Paulo é 02/12: 25/11 é o limite, 24/11 já passa
        f.setDtDia(LocalDate.of(2026, 11, 24));
        EntradaInvalidaException e = assertThrows(EntradaInvalidaException.class, () -> service.abrirDia(f));
        assertEquals(DiarioObraServiceImpl.MSG_RETROATIVO, e.getMessage());
        verify(repository, never()).inserir(any(), any(), any(), any());

        f.setDtDia(LocalDate.of(2026, 11, 25));
        when(repository.inserir(OBRA, LocalDate.of(2026, 11, 25), null, EU)).thenReturn(Optional.of(13L));
        when(repository.buscar(OBRA, 13L)).thenReturn(Optional.of(dia(13L, "ABERTO", 0, EU)));
        assertEquals(13L, service.abrirDia(f).getId());

        when(eu.acao(Modulo.DIARIO_OBRA)).thenReturn(Acao.ADMIN);
        f.setDtDia(LocalDate.of(2025, 3, 10));
        when(repository.inserir(OBRA, LocalDate.of(2025, 3, 10), null, EU)).thenReturn(Optional.of(14L));
        when(repository.buscar(OBRA, 14L)).thenReturn(Optional.of(dia(14L, "ABERTO", 0, EU)));
        assertEquals(14L, service.abrirDia(f).getId());
    }

    @Test
    void diaAntigoJaRegistradoAbreSemOLimite() {
        when(eu.acao(Modulo.DIARIO_OBRA)).thenReturn(null);
        when(repository.doDia(OBRA, LocalDate.of(2026, 1, 5))).thenReturn(Optional.of(15L));
        when(repository.buscar(OBRA, 15L)).thenReturn(Optional.of(dia(15L, "FECHADO", 2, 8L)));
        DiarioObraForm f = new DiarioObraForm();
        f.setDtDia(LocalDate.of(2026, 1, 5));
        assertEquals(15L, service.abrirDia(f).getId());
        f.setDtDia(LocalDate.of(2026, 1, 6));
        when(repository.doDia(OBRA, LocalDate.of(2026, 1, 6))).thenReturn(Optional.empty());
        assertThrows(EntradaInvalidaException.class, () -> service.abrirDia(f));
    }

    @Test
    void diaDeOutraObraNaoAparece() {
        when(repository.buscar(OBRA, 99L)).thenReturn(Optional.empty());
        assertThrows(NaoEncontradoException.class, () -> service.abrir(99L));
    }

    @Test
    void diaFechadoNaoRecebeFoto() {
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "FECHADO", 2, EU)));
        assertThrows(NegocioException.class, () -> service.adicionarFoto(10L, "a.jpg", new byte[]{1}, null));
        verify(armazenamento, never()).salvar(anyString(), anyString(), any());
    }

    @Test
    void limiteDeFotosPorDia() {
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "ABERTO", DiarioObraServiceImpl.MAX_FOTOS, EU)));
        assertThrows(NegocioException.class, () -> service.adicionarFoto(10L, "a.jpg", new byte[]{1}, null));
    }

    @Test
    void fecharSemFotoERecusado() {
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "ABERTO", 0, EU)));
        assertThrows(NegocioException.class, () -> service.fechar(10L, "dia.pdf", PDF));
    }

    @Test
    void fecharGuardaOPdfEDescartaSeOutraPessoaFechouAntes() {
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "ABERTO", 3, EU)));
        when(armazenamento.salvar(eq("dia.pdf"), anyString(), eq(PDF))).thenReturn(50L);
        when(repository.fechar(10L, 50L, EU)).thenReturn(0);
        assertThrows(ConflitoException.class, () -> service.fechar(10L, "dia.pdf", PDF));
        verify(armazenamento).apagar(50L);
    }

    private static DiarioObraReaberturaForm motivo(String m) {
        DiarioObraReaberturaForm f = new DiarioObraReaberturaForm();
        f.setTxMotivo(m);
        return f;
    }

    private static DiarioObraEventoDto evento(Long id, String cd, Long pdf) {
        DiarioObraEventoDto e = new DiarioObraEventoDto();
        e.setId(id);
        e.setCdEvento(cd);
        e.setIdArquivoPdf(pdf);
        return e;
    }

    @Test
    void reabrirExigeAdminEGuardaOPdfNoHistorico() {
        DiarioObraDto fechado = dia(10L, "FECHADO", 3, EU);
        fechado.setIdArquivoPdf(50L);
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(fechado));
        when(repository.reabrir(10L)).thenReturn(1);
        service.reabrir(10L, motivo("  Faltou a foto da torre B "));
        verify(autorizacao).exigir(Modulo.DIARIO_OBRA, Acao.ADMIN);
        verify(repository).reabrir(10L);
        verify(repository).inserirEvento(10L, "REABERTO", EU, "Faltou a foto da torre B", 50L);
        verify(armazenamento, never()).apagar(any());
    }

    @Test
    void reabrirSemMotivoERecusadoENaoMudaNada() {
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "FECHADO", 3, EU)));
        assertThrows(EntradaInvalidaException.class, () -> service.reabrir(10L, motivo("   ")));
        assertThrows(EntradaInvalidaException.class, () -> service.reabrir(10L, null));
        assertThrows(EntradaInvalidaException.class, () -> service.reabrir(10L, motivo("x".repeat(501))));
        verify(repository, never()).reabrir(any());
    }

    @Test
    void reabrirDiaJaAbertoOuQueOutraPessoaReabriuNaoGravaEvento() {
        when(repository.buscar(OBRA, 11L)).thenReturn(Optional.of(dia(11L, "ABERTO", 3, EU)));
        assertEquals(11L, service.reabrir(11L, motivo("x")).getId());
        verify(repository, never()).reabrir(11L);
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "FECHADO", 3, EU)));
        when(repository.reabrir(10L)).thenReturn(0);
        service.reabrir(10L, motivo("faltou foto"));
        verify(repository, never()).inserirEvento(any(), any(), any(), any(), any());
    }

    @Test
    void fecharGravaOEventoComOPdf() {
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "ABERTO", 3, EU)));
        when(armazenamento.salvar(eq("dia.pdf"), anyString(), eq(PDF))).thenReturn(51L);
        when(repository.fechar(10L, 51L, EU)).thenReturn(1);
        service.fechar(10L, "dia.pdf", PDF);
        verify(repository).inserirEvento(10L, "FECHADO", EU, null, 51L);
        verify(armazenamento, never()).apagar(any());
    }

    @Test
    void historicoNumeraOsPdfsNaOrdemEmQueApareceram() {
        DiarioObraDto d = dia(10L, "FECHADO", 3, EU);
        d.setIdArquivoPdf(52L);
        List<DiarioObraEventoDto> h = DiarioObraServiceImpl.historico(d, Arrays.asList(
                evento(1L, "ABERTO", null), evento(2L, "FECHADO", 51L), evento(3L, "REABERTO", 51L), evento(4L, "FECHADO", 52L)));
        assertEquals(4, h.size());
        assertNull(h.get(0).getNrVersaoPdf());
        assertEquals(1, h.get(1).getNrVersaoPdf());
        assertNull(h.get(2).getNrVersaoPdf());
        assertEquals(2, h.get(3).getNrVersaoPdf());
    }

    @Test
    void historicoDeDiaAntigoMontaAAberturaEOFechamentoAPartirDoDia() {
        DiarioObraDto d = dia(10L, "FECHADO", 3, EU);
        d.setNmCriacao("Maria");
        d.setDhCriacao(LocalDateTime.of(2026, 12, 1, 8, 0));
        d.setNmFechamento("Ana");
        d.setDhFechamento(LocalDateTime.of(2026, 12, 1, 17, 42));
        d.setIdArquivoPdf(50L);
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(d));
        when(repository.eventos(10L)).thenReturn(Collections.emptyList());
        List<DiarioObraEventoDto> h = service.abrir(10L).getEventos();
        assertEquals(List.of("ABERTO", "FECHADO"), List.of(h.get(0).getCdEvento(), h.get(1).getCdEvento()));
        assertEquals("Maria", h.get(0).getNmUsuario());
        assertEquals(EU, h.get(0).getIdUsuario());
        assertEquals("Ana", h.get(1).getNmUsuario());
        assertNull(h.get(1).getId());
        assertEquals(1, h.get(1).getNrVersaoPdf());
        // Reaberto antes do histórico existir: o PDF da reabertura é a versão 1 e o fechamento atual, a 2.
        d.setIdArquivoPdf(53L);
        when(repository.eventos(10L)).thenReturn(Collections.singletonList(evento(9L, "REABERTO", 50L)));
        h = service.abrir(10L).getEventos();
        assertEquals(List.of("ABERTO", "REABERTO", "FECHADO"), List.of(h.get(0).getCdEvento(), h.get(1).getCdEvento(), h.get(2).getCdEvento()));
        assertEquals(List.of(1, 2), List.of(h.get(1).getNrVersaoPdf(), h.get(2).getNrVersaoPdf()));
    }

    @Test
    void pdfDeUmaLinhaDoHistorico() {
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "ABERTO", 3, EU)));
        when(repository.eventos(10L)).thenReturn(Arrays.asList(evento(1L, "ABERTO", null), evento(3L, "REABERTO", 51L)));
        ArquivoDownload a = service.baixarPdfDoEvento(10L, 3L);
        verify(armazenamento).abrir(51L);
        verify(autorizacao).exigir(Modulo.DIARIO_OBRA, Acao.LEITURA);
        assertEquals(51L, a.getVersao());
        assertThrows(NaoEncontradoException.class, () -> service.baixarPdfDoEvento(10L, 1L));
        assertThrows(NaoEncontradoException.class, () -> service.baixarPdfDoEvento(10L, 99L));
    }

    @Test
    void apagarDiaDeOutraPessoaExigeAdmin() {
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "ABERTO", 1, 8L)));
        when(autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.ADMIN)).thenThrow(new AcessoNegadoException("sem acesso"));
        assertThrows(AcessoNegadoException.class, () -> service.excluir(10L));
        verify(repository, never()).excluir(any());
    }

    @Test
    void apagarODiaApagaOsArquivosDasFotosEOsPdfsDoHistorico() {
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "ABERTO", 1, EU)));
        DiarioObraFotoDto f = new DiarioObraFotoDto();
        f.setIdArquivo(70L);
        when(repository.fotos(anyList())).thenReturn(List.of(f));
        when(repository.eventos(10L)).thenReturn(Arrays.asList(evento(1L, "FECHADO", 51L), evento(2L, "REABERTO", 51L), evento(3L, "ABERTO", null)));
        service.excluir(10L);
        verify(repository).excluir(10L);
        verify(armazenamento).apagar(70L);
        verify(armazenamento).apagar(51L);
    }

    @Test
    void periodoValidaOIntervaloEVemEmOrdemCronologica() {
        assertThrows(EntradaInvalidaException.class, () -> service.periodo(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 1)));
        assertThrows(EntradaInvalidaException.class, () -> service.periodo(LocalDate.of(2025, 1, 1), LocalDate.of(2026, 12, 1)));
        DiarioObraDto novo = dia(2L, "FECHADO", 1, EU);
        DiarioObraDto velho = dia(1L, "FECHADO", 1, EU);
        when(repository.listar(OBRA, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), null)).thenReturn(List.of(novo, velho));
        DiarioObraFotoDto f = new DiarioObraFotoDto();
        f.setIdDiario(1L);
        when(repository.fotos(anyList())).thenReturn(List.of(f));
        List<DiarioObraDto> r = service.periodo(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
        assertEquals(List.of(1L, 2L), List.of(r.get(0).getId(), r.get(1).getId()));
        assertEquals(1, r.get(0).getFotos().size());
        assertEquals(0, r.get(1).getFotos().size());
    }

    private static DiarioObraFotoDto foto(Long id) {
        DiarioObraFotoDto f = new DiarioObraFotoDto();
        f.setId(id);
        f.setIdDiario(10L);
        return f;
    }

    private static DiarioObraOrdemForm ordem(Long... ids) {
        DiarioObraOrdemForm f = new DiarioObraOrdemForm();
        f.setIds(ids == null ? null : Arrays.asList(ids));
        return f;
    }

    @Test
    void ordemDasFotosRenumeraODiaInteiro() {
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "ABERTO", 3, EU)));
        when(repository.fotos(anyList())).thenReturn(List.of(foto(1L), foto(2L), foto(3L)));
        service.ordenarFotos(10L, ordem(3L, 1L, 2L));
        verify(repository).ordenarFotos(10L, List.of(3L, 1L, 2L));
        verify(autorizacao).exigir(Modulo.DIARIO_OBRA, Acao.ESCRITA);
    }

    @Test
    void ordemComFotosDiferentesDasDoDiaERecusada() {
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "ABERTO", 3, EU)));
        when(repository.fotos(anyList())).thenReturn(List.of(foto(1L), foto(2L), foto(3L)));
        assertThrows(ConflitoException.class, () -> service.ordenarFotos(10L, ordem(1L, 2L)));
        assertThrows(ConflitoException.class, () -> service.ordenarFotos(10L, ordem(1L, 1L, 2L)));
        assertThrows(ConflitoException.class, () -> service.ordenarFotos(10L, ordem(1L, 2L, 9L)));
        assertThrows(ConflitoException.class, () -> service.ordenarFotos(10L, ordem(1L, null, 2L)));
        assertThrows(ConflitoException.class, () -> service.ordenarFotos(10L, null));
        verify(repository, never()).ordenarFotos(any(), anyList());
    }

    @Test
    void ordemDeDiaFechadoOuSemFotos() {
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "FECHADO", 3, EU)));
        assertThrows(NegocioException.class, () -> service.ordenarFotos(10L, ordem(1L)));
        when(repository.buscar(OBRA, 11L)).thenReturn(Optional.of(dia(11L, "ABERTO", 0, EU)));
        when(repository.fotos(anyList())).thenReturn(Collections.emptyList());
        service.ordenarFotos(11L, ordem());
        verify(repository, never()).ordenarFotos(any(), anyList());
    }

    @Test
    void buscaSemAcentoComCuringasEscapados() {
        service.listar(null, null, "  Concretagem   da LAJE ");
        verify(repository).listar(OBRA, null, null, "%concretagem da laje%");
        assertEquals("%laje do 5º%", DiarioObraServiceImpl.padraoBusca("Laje do 5º"));
        assertEquals("%acucar e pao%", DiarioObraServiceImpl.padraoBusca("Açúcar e PÃO"));
        assertEquals("%50\\% a\\_b\\\\c%", DiarioObraServiceImpl.padraoBusca("50% a_b\\c"));
        assertNull(DiarioObraServiceImpl.padraoBusca("   "));
        assertNull(DiarioObraServiceImpl.padraoBusca(null));
        assertThrows(EntradaInvalidaException.class, () -> DiarioObraServiceImpl.padraoBusca("x".repeat(101)));
    }

    private static ObraSemDiarioDto obra(Long id, String nome) {
        ObraSemDiarioDto o = new ObraSemDiarioDto();
        o.setIdObra(id);
        o.setNmObra(nome);
        return o;
    }

    @Test
    void lembreteAvisaSoQuemTemEscritaEParticipaDaObra() {
        LocalDate hoje = LocalDate.of(2026, 12, 2);
        when(repository.obrasSemRegistro(hoje, hoje.minusDays(30))).thenReturn(List.of(obra(1L, "Sol"), obra(2L, "Lua"), obra(3L, "Mar")));
        when(acessos.ativosComAcesso(Modulo.DIARIO_OBRA, Acao.ESCRITA)).thenReturn(Set.of(7L, 8L));
        when(repository.pessoasDaObra(1L)).thenReturn(List.of(7L, 9L));
        when(repository.pessoasDaObra(2L)).thenReturn(List.of(9L));
        when(repository.pessoasDaObra(3L)).thenReturn(List.of(8L, 7L));
        service.lembrarDiaSemRegistro();
        verify(notificacoes).diarioSemRegistro(1L, "Sol", hoje, List.of(7L));
        verify(notificacoes).diarioSemRegistro(3L, "Mar", hoje, List.of(8L, 7L));
        verify(notificacoes, never()).diarioSemRegistro(eq(2L), any(), any(), anyCollection());
        verify(autorizacao, never()).exigir(any(), any());
    }

    @Test
    void lembreteSemObraPendenteNaoConsultaAcessosEFalhaNaoEscapa() {
        when(repository.obrasSemRegistro(any(), any())).thenReturn(Collections.emptyList());
        service.lembrarDiaSemRegistro();
        verify(acessos, never()).ativosComAcesso(any(), any());
        when(repository.obrasSemRegistro(any(), any())).thenThrow(new IllegalStateException("banco fora"));
        service.lembrarDiaSemRegistro();
        verify(notificacoes, never()).diarioSemRegistro(any(), any(), any(), anyCollection());
    }

    @Test
    void resumoLegendaEFotoDoDiaAberto() {
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "ABERTO", 1, EU)));
        DiarioObraForm r = new DiarioObraForm();
        r.setTxResumo("  Concretagem ");
        service.alterarResumo(10L, r);
        verify(repository).alterarResumo(10L, "Concretagem");
        r.setTxResumo("x".repeat(2001));
        assertThrows(EntradaInvalidaException.class, () -> service.alterarResumo(10L, r));

        DiarioObraFotoDto f = foto(20L);
        f.setIdArquivo(70L);
        f.setNrOrdem(2);
        when(repository.foto(20L)).thenReturn(Optional.of(f));
        br.com.nord_tool_backend.form.DiarioObraFotoForm ff = new br.com.nord_tool_backend.form.DiarioObraFotoForm();
        ff.setTxLegenda(" Fachada ");
        service.alterarFoto(20L, ff);
        verify(repository).alterarFoto(20L, "Fachada", 2);
        ff.setNrOrdem(1);
        ff.setTxLegenda(null);
        service.alterarFoto(20L, ff);
        verify(repository).alterarFoto(20L, null, 1);

        service.baixarFoto(20L);
        verify(armazenamento).abrir(70L);
        service.excluirFoto(20L);
        verify(repository).excluirFoto(20L);
        verify(armazenamento).apagar(70L);
        when(repository.foto(21L)).thenReturn(Optional.empty());
        assertThrows(NaoEncontradoException.class, () -> service.excluirFoto(21L));
    }

    @Test
    void adicionarFotoGuardaOArquivo() {
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "ABERTO", 1, EU)));
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1};
        when(armazenamento.salvar("a.jpg", "image/jpeg", jpeg)).thenReturn(71L);
        when(repository.inserirFoto(10L, 71L, "Laje", EU)).thenReturn(22L);
        when(repository.foto(22L)).thenReturn(Optional.of(foto(22L)));
        assertEquals(22L, service.adicionarFoto(10L, "a.jpg", jpeg, " Laje ").getId());
    }

    @Test
    void pdfDoDiaSoDepoisDeFechar() {
        DiarioObraDto d = dia(10L, "ABERTO", 1, EU);
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(d));
        assertThrows(NaoEncontradoException.class, () -> service.baixarPdf(10L));
        d.setIdArquivoPdf(50L);
        assertEquals(50L, service.baixarPdf(10L).getVersao());
    }
}
