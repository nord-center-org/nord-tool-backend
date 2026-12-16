package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.FiltroHistoricoControleChaves;
import br.com.nord_tool_backend.domain.ItemControleChavesConsulta;
import br.com.nord_tool_backend.domain.ObraControleChaves;
import br.com.nord_tool_backend.domain.RequisicaoChave;
import br.com.nord_tool_backend.domain.RequisicaoChaveConsulta;
import br.com.nord_tool_backend.dto.ApartamentoControleChavesDto;
import br.com.nord_tool_backend.dto.ConfiguracaoControleChavesDto;
import br.com.nord_tool_backend.dto.DashboardControleChavesDto;
import br.com.nord_tool_backend.dto.FerramentaControleChavesDto;
import br.com.nord_tool_backend.dto.ObraControleChavesDto;
import br.com.nord_tool_backend.dto.PaginaRetiradasControleChavesDto;
import br.com.nord_tool_backend.dto.PessoaControleChavesDto;
import br.com.nord_tool_backend.dto.RetiradaControleChavesDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.CancelamentoControleChavesForm;
import br.com.nord_tool_backend.form.ConfiguracaoControleChavesForm;
import br.com.nord_tool_backend.form.ConsultaHistoricoControleChavesForm;
import br.com.nord_tool_backend.form.NovaRetiradaControleChavesForm;
import br.com.nord_tool_backend.form.NovaRetiradaLoteControleChavesForm;
import br.com.nord_tool_backend.form.RecebimentoControleChavesForm;
import br.com.nord_tool_backend.form.RecebimentoLoteControleChavesForm;
import br.com.nord_tool_backend.repository.ConfiguracaoSistemaRepository;
import br.com.nord_tool_backend.repository.ControleChavesRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.NotificacaoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ControleChavesServiceImplTest {

    /** "Agora" dos testes: 16/12/2026 às 10h em São Paulo. */
    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 16, 10, 0);
    private static final LocalDateTime DT_RETIRADA = LocalDateTime.of(2026, 12, 16, 8, 30);
    private static final LocalDateTime DT_RECEBIMENTO = LocalDateTime.of(2026, 12, 16, 17, 45);

    @Mock
    private ControleChavesRepository repository;
    @Mock
    private AutorizacaoService autorizacao;
    @Mock
    private ConfiguracaoSistemaRepository configuracao;
    @Mock
    private NotificacaoService notificacao;

    private ControleChavesServiceImpl service;

    @BeforeEach
    void preparar() {
        Clock clock = Clock.fixed(AGORA.atZone(ControleChavesServiceImpl.FUSO).toInstant(), ControleChavesServiceImpl.FUSO);
        service = new ControleChavesServiceImpl(repository, autorizacao, configuracao, notificacao, clock);
        lenient().when(autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.LEITURA)).thenReturn(logado(8L, Acao.LEITURA));
        lenient().when(autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.ESCRITA)).thenReturn(logado(8L, Acao.ESCRITA));
        lenient().when(autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.ADMIN)).thenReturn(logado(1L, Acao.ADMIN));
        lenient().when(repository.usuarioAtivo(7L)).thenReturn(true);
        lenient().when(repository.itemNoEscopo(any(), any())).thenReturn(true);
        lenient().when(repository.itemEmCampo(any(), any())).thenReturn(Optional.empty());
        lenient().when(configuracao.buscar(ControleChavesServiceImpl.CHAVE_CARGOS_LIBERADORES)).thenReturn(Optional.empty());
    }

    private static UsuarioAutenticado logado(long id, Acao acao) {
        Map<Modulo, Acao> permissoes = new EnumMap<>(Modulo.class);
        permissoes.put(Modulo.CONTROLE_CHAVES, acao);
        return new UsuarioAutenticado(id, "u@obra.com", "USER", permissoes, 0, Instant.now());
    }

    private static RequisicaoChaveConsulta aberta(Long id) {
        RequisicaoChaveConsulta c = new RequisicaoChaveConsulta();
        c.setIdRequisicao(id);
        c.setCdRetirada("RET-2026-" + String.format("%06d", id));
        c.setDtRetirada(DT_RETIRADA);
        c.setNmStatusRequisicao("ABERTO");
        c.setCdTipoItemRequisicao("APARTAMENTO");
        c.setIdApartamentoVistoria(10L);
        c.setNmApartamentoVistoria("N1-01-0101");
        c.setIdUserRetirada(7L);
        c.setNmPessoaRetirante("Ana Lima");
        c.setIdUserLiberacao(8L);
        c.setInRecebedor(false);
        return c;
    }

    private static RequisicaoChaveConsulta recebida(Long id, Long idRecebedor) {
        RequisicaoChaveConsulta c = aberta(id);
        c.setNmStatusRequisicao("RECEBIDO");
        c.setDtRecebimento(DT_RECEBIMENTO);
        c.setIdUserRecebimento(idRecebedor);
        c.setInRecebedor(true);
        return c;
    }

    private static ItemControleChavesConsulta item(Long id, String nome, String status, String cdAberta) {
        ItemControleChavesConsulta i = new ItemControleChavesConsulta();
        i.setId(id);
        i.setNome(nome);
        i.setNmStatusVistoria(status);
        i.setCdRetiradaAberta(cdAberta);
        i.setNmPessoaRetirante(cdAberta == null ? null : "Ana Lima");
        i.setDtRetiradaAberta(cdAberta == null ? null : DT_RETIRADA);
        return i;
    }

    private static ObraControleChaves fase(long idFase, String nmFase, String cdFase, long idObra, String nmObra) {
        ObraControleChaves f = new ObraControleChaves();
        f.setIdFase(idFase);
        f.setNmFase(nmFase);
        f.setCdFase(cdFase);
        f.setIdObra(idObra);
        f.setNmObra(nmObra);
        return f;
    }

    private static NovaRetiradaControleChavesForm formApartamento() {
        return NovaRetiradaControleChavesForm.builder().nmTipoItem("apartamento").idApartamentoVistoria(10L).idUserRetirada(7L).build();
    }

    private void criandoComId(long id) {
        when(repository.proximoIdRequisicao()).thenReturn(id);
        when(repository.criarRetirada(any())).thenAnswer(inv -> ((RequisicaoChave) inv.getArgument(0)).getId());
        when(repository.buscarPorId(id)).thenReturn(aberta(id));
    }

    // ---------------------------------------------------------------- consultas

    @Test
    void listarPessoasExigeLeitura() {
        PessoaControleChavesDto p = new PessoaControleChavesDto(7L, "Ana Lima", "Eletricista", "Nord");
        when(repository.listarPessoas()).thenReturn(List.of(p));
        assertEquals(List.of(p), service.listarPessoas());
        verify(autorizacao).exigir(Modulo.CONTROLE_CHAVES, Acao.LEITURA);
    }

    @Test
    void obrasSaoAsFasesCadastradasComIdDaFase() {
        when(repository.listarObras()).thenReturn(List.of(fase(1, "Nord 1", "N1", 1, "Nord"), fase(2, "Nord 2", "N2", 1, "Nord")));
        List<ObraControleChavesDto> obras = service.listarObras();
        assertEquals("1", obras.get(0).getIdObra());
        assertEquals("Nord 1", obras.get(0).getNmObra());
        assertEquals("Nord 2", obras.get(1).getNmObra());
    }

    @Test
    void comVariasObrasORotuloLevaONomeDaObra() {
        when(repository.listarObras()).thenReturn(List.of(fase(1, "Nord 1", "N1", 1, "Nord"), fase(5, " ", "EN", 2, "Energy"),
                fase(6, null, null, 2, "Energy")));
        List<ObraControleChavesDto> obras = service.listarObras();
        assertEquals("Nord · Nord 1", obras.get(0).getNmObra());
        assertEquals("Energy · EN", obras.get(1).getNmObra());
        assertEquals("Energy · Fase 6", obras.get(2).getNmObra());
    }

    @Test
    void listarApartamentosFiltraNoBancoEMarcaEmCampoEEntregue() {
        when(repository.fasesDaObra("N1")).thenReturn(List.of(1L));
        when(repository.listarApartamentos("%0101%", "", List.of(1L), 20, 40L)).thenReturn(List.of(
                item(10L, "N1-01-0101", "Em andamento", "RET-2026-000005"),
                item(11L, "N1-01-0102", " aprovado dat ", null),
                item(12L, "N1-01-0103", null, null)));
        List<ApartamentoControleChavesDto> lista = service.listarApartamentos(" 0101 ", " N1 ", null, 0, 2);
        assertTrue(lista.get(0).getInEmCampo());
        assertEquals("Ana Lima", lista.get(0).getNmPessoaRetirante());
        assertEquals("2026-12-16T08:30:00", lista.get(0).getDtRetirada());
        assertFalse(lista.get(0).getInEntregue());
        assertTrue(lista.get(1).getInEntregue());
        assertFalse(lista.get(1).getInEmCampo());
        assertNull(lista.get(1).getDtRetirada());
        assertFalse(lista.get(2).getInEntregue());
    }

    @Test
    void obraQueNaoExisteMaisNaoFiltra() {
        when(repository.fasesDaObra("Antiga")).thenReturn(Collections.emptyList());
        when(repository.listarApartamentos("", "QUADRO", null, 100, 0L)).thenReturn(Collections.emptyList());
        assertTrue(service.listarApartamentos(null, "Antiga", " quadro ", 500, -3).isEmpty());
    }

    @Test
    void grupoDeApartamentosValidado() {
        when(repository.listarApartamentos("", "ENTREGUE", null, 20, 0L)).thenReturn(Collections.emptyList());
        service.listarApartamentos("", null, "entregue", 20, 0);
        verify(repository).listarApartamentos("", "ENTREGUE", null, 20, 0L);
        assertThrows(EntradaInvalidaException.class, () -> service.listarApartamentos("", null, "PERDIDOS", 20, 0));
    }

    @Test
    void listarFerramentasMostraQuemEstaComElas() {
        when(repository.listarFerramentas(eq("%furadeira%"), isNull(), eq(20), eq(0L))).thenReturn(List.of(
                item(3L, "Furadeira", null, "RET-2026-000009"), item(4L, "Escada", null, null)));
        List<FerramentaControleChavesDto> lista = service.listarFerramentas("furadeira", "", 20, 0);
        assertTrue(lista.get(0).getInEmCampo());
        assertEquals("RET-2026-000009", lista.get(0).getCdCodigoRetirada());
        assertFalse(lista.get(1).getInEmCampo());
        verify(repository, never()).fasesDaObra(anyString());
    }

    @Test
    void buscaEscapaCuringas() {
        assertEquals("", ControleChavesServiceImpl.padraoBusca("  "));
        assertEquals("%50\\%\\_a\\\\b%", ControleChavesServiceImpl.padraoBusca(" 50%_a\\b "));
    }

    @Test
    void dashboardContaNoBancoNaObraEAgrupaPorPessoa() {
        when(repository.fasesDaObra("1")).thenReturn(List.of(1L));
        RequisicaoChaveConsulta a1 = aberta(1L);
        RequisicaoChaveConsulta a2 = aberta(2L);
        RequisicaoChaveConsulta a3 = aberta(3L);
        a3.setIdUserRetirada(9L);
        a3.setNmPessoaRetirante("Bruno");
        RequisicaoChaveConsulta legado = aberta(4L);
        legado.setIdUserRetirada(null);
        legado.setNmPessoaRetirante(null);
        when(repository.listarAbertas(List.of(1L), 200)).thenReturn(List.of(a1, a2, a3, legado));
        when(repository.contarChavesEmCampo(List.of(1L))).thenReturn(4L);
        when(repository.contarChavesNoQuadro(List.of(1L))).thenReturn(30L);
        when(repository.contarChavesEntregues(List.of(1L))).thenReturn(12L);

        DashboardControleChavesDto d = service.buscarDashboard(0, "1");

        assertEquals(4L, d.getQtChavesEmCampo());
        assertEquals(30L, d.getQtChavesNoQuadro());
        assertEquals(12L, d.getQtChavesEntregues());
        assertEquals(4, d.getRetiradasAbertas().size());
        assertEquals("1", d.getIdObraAplicada());
        assertEquals("Ana Lima", d.getPorPessoa().get(0).getNmPessoaRetirante());
        assertEquals(2L, d.getPorPessoa().get(0).getQtItens());
        assertEquals(3, d.getPorPessoa().size());
        assertTrue(d.getPorPessoa().stream().anyMatch(p -> "Sem nome".equals(p.getNmPessoaRetirante())));
    }

    @Test
    void dashboardSemObraNaoAplicaObraELimitaAbertas() {
        when(repository.listarAbertas(null, 200)).thenReturn(Collections.emptyList());
        DashboardControleChavesDto d = service.buscarDashboard(999, null);
        assertNull(d.getIdObraAplicada());
        when(repository.listarAbertas(null, 5)).thenReturn(Collections.emptyList());
        service.buscarDashboard(5, " ");
        verify(repository).listarAbertas(null, 5);
    }

    @Test
    void registroInconsistenteNaoDerrubaALista() {
        RequisicaoChaveConsulta quebrada = aberta(9L);
        quebrada.setDtRecebimento(DT_RECEBIMENTO);
        when(repository.listarAbertas(null, 200)).thenReturn(List.of(quebrada, aberta(1L)));
        DashboardControleChavesDto d = service.buscarDashboard(0, null);
        assertTrue(d.getRetiradasAbertas().get(0).getInDadosIncompletos());
        assertFalse(d.getRetiradasAbertas().get(1).getInDadosIncompletos());
    }

    @Test
    void historicoFiltraEPaginaNoBancoComTotal() {
        when(repository.fasesDaObra("2")).thenReturn(List.of(2L, 3L));
        when(repository.listarHistorico(any())).thenReturn(List.of(recebida(5L, 8L)));
        when(repository.contarHistorico(any())).thenReturn(41L);

        PaginaRetiradasControleChavesDto pagina = service.listarHistorico(ConsultaHistoricoControleChavesForm.builder()
                .busca("ana").status("recebido").idObra("2").de(LocalDate.of(2026, 12, 1)).ate(LocalDate.of(2026, 12, 16))
                .idApartamentoVistoria(10L).idFerramenta(null).idUserRetirada(7L).limite(20).pagina(2).build());

        ArgumentCaptor<FiltroHistoricoControleChaves> filtro = ArgumentCaptor.forClass(FiltroHistoricoControleChaves.class);
        verify(repository).listarHistorico(filtro.capture());
        FiltroHistoricoControleChaves f = filtro.getValue();
        assertEquals("%ana%", f.getBusca());
        assertEquals("RECEBIDO", f.getStatus());
        assertEquals(List.of(2L, 3L), f.getFasesObra());
        assertEquals(LocalDateTime.of(2026, 12, 1, 0, 0), f.getDe());
        assertEquals(LocalDateTime.of(2026, 12, 17, 0, 0), f.getAte());
        assertEquals(10L, f.getIdApartamentoVistoria());
        assertEquals(7L, f.getIdUserRetirada());
        assertEquals(40L, f.getOffset());
        assertEquals(41L, pagina.getTotal());
        assertEquals(2, pagina.getPagina());
        assertEquals(20, pagina.getLimite());
        assertEquals(1, pagina.getItens().size());
    }

    @Test
    void historicoSemFiltrosUsaOPeriodoTodo() {
        when(repository.listarHistorico(any())).thenReturn(Collections.emptyList());
        service.listarHistorico(null);
        ArgumentCaptor<FiltroHistoricoControleChaves> filtro = ArgumentCaptor.forClass(FiltroHistoricoControleChaves.class);
        verify(repository).listarHistorico(filtro.capture());
        assertEquals("", filtro.getValue().getStatus());
        assertEquals("", filtro.getValue().getBusca());
        assertNull(filtro.getValue().getFasesObra());
        assertEquals(1900, filtro.getValue().getDe().getYear());
        assertEquals(3000, filtro.getValue().getAte().getYear());
        assertEquals(20, filtro.getValue().getLimite());
    }

    @Test
    void historicoRecusaPeriodoInvertidoEStatusDesconhecido() {
        ConsultaHistoricoControleChavesForm invertido = ConsultaHistoricoControleChavesForm.builder()
                .de(LocalDate.of(2026, 12, 10)).ate(LocalDate.of(2026, 12, 1)).build();
        assertThrows(EntradaInvalidaException.class, () -> service.listarHistorico(invertido));
        ConsultaHistoricoControleChavesForm status = ConsultaHistoricoControleChavesForm.builder().status("PERDIDO").build();
        assertThrows(EntradaInvalidaException.class, () -> service.listarHistorico(status));
        verify(repository, never()).listarHistorico(any());
    }

    @Test
    void historicoAceitaCancelado() {
        when(repository.listarHistorico(any())).thenReturn(Collections.emptyList());
        service.listarHistorico(ConsultaHistoricoControleChavesForm.builder().status("cancelado").build());
        ArgumentCaptor<FiltroHistoricoControleChaves> filtro = ArgumentCaptor.forClass(FiltroHistoricoControleChaves.class);
        verify(repository).listarHistorico(filtro.capture());
        assertEquals("CANCELADO", filtro.getValue().getStatus());
    }

    @Test
    void buscaPorCodigoAceitaCodigoNumeroEEtiqueta() {
        when(repository.buscarAbertaPorCodigo(anyString(), any())).thenReturn(Optional.of(aberta(123L)));
        assertEquals(123L, service.buscarAbertaPorCodigo(" ret-2026-000123 ").getIdRequisicao());
        verify(repository).buscarAbertaPorCodigo("RET-2026-000123", 123L);
        service.buscarAbertaPorCodigo("123");
        verify(repository).buscarAbertaPorCodigo("123", 123L);
        service.buscarAbertaPorCodigo("chave: n1-01-0101");
        verify(repository).buscarAbertaPorCodigo("N1-01-0101", null);
    }

    @Test
    void buscaPorCodigoVaziaOuInexistente() {
        assertThrows(EntradaInvalidaException.class, () -> service.buscarAbertaPorCodigo(null));
        assertThrows(EntradaInvalidaException.class, () -> service.buscarAbertaPorCodigo("CHAVE: "));
        when(repository.buscarAbertaPorCodigo("RET-1", null)).thenReturn(Optional.empty());
        NaoEncontradoException e = assertThrows(NaoEncontradoException.class, () -> service.buscarAbertaPorCodigo("ret-1"));
        assertTrue(e.getMessage().contains("RET-1"));
    }

    // ---------------------------------------------------------------- retirada

    @Test
    void criarRetiradaGeraCodigoPeloNumeroELiberadorELogado() {
        criandoComId(123L);
        NovaRetiradaControleChavesForm form = formApartamento();
        form.setDtPrevisaoDevolucao(LocalDateTime.of(2026, 12, 16, 17, 0));
        form.setDsMotivo("  Vistoria ");

        RetiradaControleChavesDto dto = service.criarRetirada(form);

        ArgumentCaptor<RequisicaoChave> gravada = ArgumentCaptor.forClass(RequisicaoChave.class);
        verify(repository).criarRetirada(gravada.capture());
        RequisicaoChave r = gravada.getValue();
        assertEquals(123L, r.getId());
        assertEquals("RET-2026-000123", r.getCdRetirada());
        assertEquals(8L, r.getIdUserLiberacao());
        assertEquals("APARTAMENTO", r.getCdTipoItemRequisicao());
        assertEquals("ABERTO", r.getNmStatusRequisicao());
        assertEquals(AGORA, r.getDtRetirada());
        assertEquals("Vistoria", r.getDsMotivo());
        assertNull(r.getCdLoteRetirada());
        assertEquals(LocalDateTime.of(2026, 12, 16, 17, 0), r.getDtPrevisaoDevolucao());
        assertEquals(123L, dto.getIdRequisicao());
    }

    @Test
    void codigosNuncaSeRepetem() {
        Set<String> codigos = LongStream.rangeClosed(1, 1000)
                .mapToObj(id -> ControleChavesServiceImpl.codigo("RET", 2026, id))
                .collect(Collectors.toCollection(HashSet::new));
        assertEquals(1000, codigos.size());
        assertEquals("RET-2026-1234567", ControleChavesServiceImpl.codigo("RET", 2026, 1234567L));
    }

    @Test
    void criarRetiradaDeFerramentaComMotivoEmBranco() {
        criandoComId(5L);
        NovaRetiradaControleChavesForm form = NovaRetiradaControleChavesForm.builder()
                .nmTipoItem("FERRAMENTA").idFerramenta(3L).idUserRetirada(7L).dsMotivo("  ").build();
        service.criarRetirada(form);
        ArgumentCaptor<RequisicaoChave> gravada = ArgumentCaptor.forClass(RequisicaoChave.class);
        verify(repository).criarRetirada(gravada.capture());
        assertEquals("FERRAMENTA", gravada.getValue().getCdTipoItemRequisicao());
        assertNull(gravada.getValue().getDsMotivo());
    }

    @Test
    void chaveQueJaEstaEmCampoNaoSaiDeNovoEDizComQuem() {
        when(repository.itemEmCampo(10L, null)).thenReturn(Optional.of(aberta(4L)));
        EntradaInvalidaException e = assertThrows(EntradaInvalidaException.class, () -> service.criarRetirada(formApartamento()));
        assertEquals("Essa chave já está em campo com Ana Lima desde 08:30 (RET-2026-000004).", e.getMessage());
        verify(repository, never()).criarRetirada(any());
    }

    @Test
    void mensagemDeItemEmCampoDeOutroDiaEDeFerramenta() {
        RequisicaoChaveConsulta ferramenta = aberta(4L);
        ferramenta.setIdApartamentoVistoria(null);
        ferramenta.setIdFerramenta(3L);
        ferramenta.setNmPessoaRetirante(null);
        ferramenta.setDtRetirada(LocalDateTime.of(2026, 12, 14, 7, 5));
        assertEquals("Essa ferramenta já está em campo com outra pessoa desde 14/12 às 07:05 (RET-2026-000004).",
                ControleChavesServiceImpl.mensagemItemEmCampo(ferramenta, AGORA.toLocalDate()));
        ferramenta.setDtRetirada(null);
        assertEquals("Essa ferramenta já está em campo com outra pessoa (RET-2026-000004).",
                ControleChavesServiceImpl.mensagemItemEmCampo(ferramenta, AGORA.toLocalDate()));
    }

    @Test
    void criarRetiradaValidaEntrada() {
        assertThrows(EntradaInvalidaException.class, () -> service.criarRetirada(null));
        assertThrows(EntradaInvalidaException.class, () -> service.criarRetirada(NovaRetiradaControleChavesForm.builder()
                .nmTipoItem("APARTAMENTO").idApartamentoVistoria(10L).build()));
        assertThrows(EntradaInvalidaException.class, () -> service.criarRetirada(NovaRetiradaControleChavesForm.builder()
                .nmTipoItem("CARRO").idApartamentoVistoria(10L).idUserRetirada(7L).build()));
        assertThrows(EntradaInvalidaException.class, () -> service.criarRetirada(NovaRetiradaControleChavesForm.builder()
                .nmTipoItem("APARTAMENTO").idApartamentoVistoria(10L).idFerramenta(3L).idUserRetirada(7L).build()));
        assertThrows(EntradaInvalidaException.class, () -> service.criarRetirada(NovaRetiradaControleChavesForm.builder()
                .nmTipoItem("APARTAMENTO").idUserRetirada(7L).build()));
        assertThrows(EntradaInvalidaException.class, () -> service.criarRetirada(NovaRetiradaControleChavesForm.builder()
                .nmTipoItem("FERRAMENTA").idApartamentoVistoria(10L).idUserRetirada(7L).build()));
        assertThrows(EntradaInvalidaException.class, () -> service.criarRetirada(NovaRetiradaControleChavesForm.builder()
                .nmTipoItem("FERRAMENTA").idFerramenta(3L).idApartamentoVistoria(10L).idUserRetirada(7L).build()));
        verify(repository, never()).criarRetirada(any());
    }

    @Test
    void criarRetiradaForaDoEscopoOuComPessoaInativa() {
        when(repository.itemNoEscopo(10L, null)).thenReturn(false);
        assertThrows(EntradaInvalidaException.class, () -> service.criarRetirada(formApartamento()));
        when(repository.itemNoEscopo(10L, null)).thenReturn(true);
        when(repository.usuarioAtivo(7L)).thenReturn(false);
        EntradaInvalidaException e = assertThrows(EntradaInvalidaException.class, () -> service.criarRetirada(formApartamento()));
        assertEquals("Quem retira precisa ser um usuário ativo", e.getMessage());
    }

    @Test
    void previsaoNoPassadoSoERecusadaDepoisDeUmDia() {
        criandoComId(6L);
        NovaRetiradaControleChavesForm ontemAMeiaHora = formApartamento();
        ontemAMeiaHora.setDtPrevisaoDevolucao(AGORA.minusHours(2));
        service.criarRetirada(ontemAMeiaHora);

        NovaRetiradaControleChavesForm antigo = formApartamento();
        antigo.setDtPrevisaoDevolucao(AGORA.minusDays(2));
        assertThrows(EntradaInvalidaException.class, () -> service.criarRetirada(antigo));
    }

    @Test
    void cargoForaDaListaNaoLibera() {
        when(configuracao.buscar(ControleChavesServiceImpl.CHAVE_CARGOS_LIBERADORES)).thenReturn(Optional.of("3, 4,x"));
        when(repository.cargoDoUsuario(8L)).thenReturn(Optional.of(5L));
        AcessoNegadoException e = assertThrows(AcessoNegadoException.class, () -> service.criarRetirada(formApartamento()));
        assertTrue(e.getMessage().contains("cargo"));
        when(repository.cargoDoUsuario(8L)).thenReturn(Optional.empty());
        assertThrows(AcessoNegadoException.class, () -> service.criarRetirada(formApartamento()));
        verify(repository, never()).criarRetirada(any());
    }

    @Test
    void cargoDaListaLiberaEAdministradorSempreLibera() {
        when(configuracao.buscar(ControleChavesServiceImpl.CHAVE_CARGOS_LIBERADORES)).thenReturn(Optional.of("3,4"));
        when(repository.cargoDoUsuario(8L)).thenReturn(Optional.of(4L));
        criandoComId(7L);
        service.criarRetirada(formApartamento());

        when(autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.ESCRITA)).thenReturn(logado(1L, Acao.ADMIN));
        when(repository.proximoIdRequisicao()).thenReturn(7L);
        service.criarRetirada(formApartamento());
        verify(repository, never()).cargoDoUsuario(1L);
        verify(repository, times(2)).criarRetirada(any());
    }

    @Test
    void lerIdsIgnoraLixo() {
        assertEquals(Arrays.asList(1L, 2L), ControleChavesServiceImpl.lerIds(" 1,2,,abc,0,2,-3"));
    }

    @Test
    void loteCriaUmaRetiradaPorChaveNoMesmoLote() {
        when(repository.proximoIdRequisicao()).thenReturn(40L, 41L);
        when(repository.criarRetirada(any())).thenAnswer(inv -> ((RequisicaoChave) inv.getArgument(0)).getId());
        when(repository.buscarPorId(anyLong())).thenAnswer(inv -> aberta(inv.getArgument(0)));
        NovaRetiradaLoteControleChavesForm form = NovaRetiradaLoteControleChavesForm.builder()
                .nmTipoItem("APARTAMENTO").idsItem(Arrays.asList(10L, 11L, 10L, null, -1L)).idUserRetirada(7L)
                .dtPrevisaoDevolucao(LocalDateTime.of(2026, 12, 16, 17, 0)).dsMotivo("Reparo").build();

        List<RetiradaControleChavesDto> criadas = service.criarRetiradaLote(form);

        assertEquals(2, criadas.size());
        ArgumentCaptor<RequisicaoChave> gravadas = ArgumentCaptor.forClass(RequisicaoChave.class);
        verify(repository, times(2)).criarRetirada(gravadas.capture());
        assertEquals("LOT-2026-000040", gravadas.getAllValues().get(0).getCdLoteRetirada());
        assertEquals("LOT-2026-000040", gravadas.getAllValues().get(1).getCdLoteRetirada());
        assertEquals("RET-2026-000041", gravadas.getAllValues().get(1).getCdRetirada());
        assertEquals(11L, gravadas.getAllValues().get(1).getIdApartamentoVistoria());
        assertEquals("Reparo", gravadas.getAllValues().get(1).getDsMotivo());
    }

    @Test
    void loteDeFerramentas() {
        when(repository.proximoIdRequisicao()).thenReturn(50L);
        when(repository.criarRetirada(any())).thenAnswer(inv -> ((RequisicaoChave) inv.getArgument(0)).getId());
        when(repository.buscarPorId(50L)).thenReturn(aberta(50L));
        service.criarRetiradaLote(NovaRetiradaLoteControleChavesForm.builder()
                .nmTipoItem("ferramenta").idsItem(List.of(3L)).idUserRetirada(7L).build());
        ArgumentCaptor<RequisicaoChave> gravada = ArgumentCaptor.forClass(RequisicaoChave.class);
        verify(repository).criarRetirada(gravada.capture());
        assertEquals(3L, gravada.getValue().getIdFerramenta());
        assertNull(gravada.getValue().getIdApartamentoVistoria());
        assertNull(gravada.getValue().getDsMotivo());
    }

    @Test
    void loteValidaTudoAntesDeGravar() {
        assertThrows(EntradaInvalidaException.class, () -> service.criarRetiradaLote(null));
        assertThrows(EntradaInvalidaException.class, () -> service.criarRetiradaLote(NovaRetiradaLoteControleChavesForm.builder()
                .nmTipoItem("APARTAMENTO").idsItem(List.of(10L)).build()));
        assertThrows(EntradaInvalidaException.class, () -> service.criarRetiradaLote(NovaRetiradaLoteControleChavesForm.builder()
                .nmTipoItem("APARTAMENTO").idUserRetirada(7L).build()));
        List<Long> muitos = LongStream.rangeClosed(1, 51).boxed().collect(Collectors.toList());
        assertThrows(EntradaInvalidaException.class, () -> service.criarRetiradaLote(NovaRetiradaLoteControleChavesForm.builder()
                .nmTipoItem("APARTAMENTO").idsItem(muitos).idUserRetirada(7L).build()));
        when(repository.itemNoEscopo(11L, null)).thenReturn(false);
        assertThrows(EntradaInvalidaException.class, () -> service.criarRetiradaLote(NovaRetiradaLoteControleChavesForm.builder()
                .nmTipoItem("APARTAMENTO").idsItem(List.of(10L, 11L)).idUserRetirada(7L).build()));
        when(repository.itemNoEscopo(11L, null)).thenReturn(true);
        when(repository.itemEmCampo(11L, null)).thenReturn(Optional.of(aberta(3L)));
        assertThrows(EntradaInvalidaException.class, () -> service.criarRetiradaLote(NovaRetiradaLoteControleChavesForm.builder()
                .nmTipoItem("APARTAMENTO").idsItem(List.of(10L, 11L)).idUserRetirada(7L).build()));
        verify(repository, never()).criarRetirada(any());
        verify(repository, never()).proximoIdRequisicao();
    }

    // ---------------------------------------------------------------- devolução

    @Test
    void receberComQuemRetirouPorPadrao() {
        when(repository.buscarPorId(5L)).thenReturn(aberta(5L), recebida(5L, 8L));
        RetiradaControleChavesDto dto = service.receberRetirada(5L, null);
        verify(repository).receberRetirada(5L, 8L, 7L, AGORA, "RECEBIDO");
        assertEquals("RECEBIDO", dto.getNmStatusRetiradaControle());
    }

    @Test
    void receberDeOutraPessoaAtiva() {
        when(repository.buscarPorId(5L)).thenReturn(aberta(5L), recebida(5L, 8L));
        when(repository.usuarioAtivo(9L)).thenReturn(true);
        service.receberRetirada(5L, RecebimentoControleChavesForm.builder().idUserDevolucao(9L).build());
        verify(repository).receberRetirada(5L, 8L, 9L, AGORA, "RECEBIDO");
    }

    @Test
    void receberDaPropriaPessoaInformadaNaoConfereDeNovo() {
        when(repository.buscarPorId(5L)).thenReturn(aberta(5L), recebida(5L, 8L));
        service.receberRetirada(5L, RecebimentoControleChavesForm.builder().idUserDevolucao(7L).build());
        verify(repository).receberRetirada(5L, 8L, 7L, AGORA, "RECEBIDO");
        verify(repository, never()).usuarioAtivo(anyLong());
    }

    @Test
    void receberDePessoaInativaFalha() {
        when(repository.buscarPorId(5L)).thenReturn(aberta(5L));
        when(repository.usuarioAtivo(9L)).thenReturn(false);
        assertThrows(EntradaInvalidaException.class,
                () -> service.receberRetirada(5L, RecebimentoControleChavesForm.builder().idUserDevolucao(9L).build()));
        verify(repository, never()).receberRetirada(any(), any(), any(), any(), any());
    }

    @Test
    void naoRecebeDevolvidaCanceladaInvalidaOuInconsistente() {
        assertThrows(EntradaInvalidaException.class, () -> service.receberRetirada(0L, null));
        when(repository.buscarPorId(5L)).thenReturn(recebida(5L, 8L));
        EntradaInvalidaException devolvida = assertThrows(EntradaInvalidaException.class, () -> service.receberRetirada(5L, null));
        assertEquals("Essa chave já foi devolvida", devolvida.getMessage());
        RequisicaoChaveConsulta cancelada = aberta(6L);
        cancelada.setNmStatusRequisicao("CANCELADO");
        when(repository.buscarPorId(6L)).thenReturn(cancelada);
        EntradaInvalidaException e = assertThrows(EntradaInvalidaException.class, () -> service.receberRetirada(6L, null));
        assertEquals("Essa retirada foi cancelada", e.getMessage());
        RequisicaoChaveConsulta quebrada = aberta(7L);
        quebrada.setIdUserRecebimento(3L);
        when(repository.buscarPorId(7L)).thenReturn(quebrada);
        assertThrows(EntradaInvalidaException.class, () -> service.receberRetirada(7L, null));
        RequisicaoChaveConsulta statusEstranho = aberta(8L);
        statusEstranho.setNmStatusRequisicao("SUMIU");
        when(repository.buscarPorId(8L)).thenReturn(statusEstranho);
        assertThrows(EntradaInvalidaException.class, () -> service.receberRetirada(8L, null));
        verify(repository, never()).receberRetirada(any(), any(), any(), any(), any());
    }

    @Test
    void recebidaPorOutroUsuarioNoMesmoInstanteFalha() {
        when(repository.buscarPorId(5L)).thenReturn(aberta(5L), recebida(5L, 99L));
        assertThrows(EntradaInvalidaException.class, () -> service.receberRetirada(5L, null));
    }

    @Test
    void receberVariasDeUmaVez() {
        when(repository.buscarPorId(5L)).thenReturn(aberta(5L), recebida(5L, 8L));
        when(repository.buscarPorId(6L)).thenReturn(aberta(6L), recebida(6L, 8L));
        List<RetiradaControleChavesDto> recebidas = service.receberRetiradaLote(RecebimentoLoteControleChavesForm.builder()
                .idsRequisicao(Arrays.asList(5L, 6L, 5L)).build());
        assertEquals(2, recebidas.size());
        verify(repository).receberRetirada(5L, 8L, 7L, AGORA, "RECEBIDO");
        verify(repository).receberRetirada(6L, 8L, 7L, AGORA, "RECEBIDO");
    }

    @Test
    void receberVariasValidaSelecao() {
        assertThrows(EntradaInvalidaException.class, () -> service.receberRetiradaLote(null));
        assertThrows(EntradaInvalidaException.class, () -> service.receberRetiradaLote(RecebimentoLoteControleChavesForm.builder()
                .idsRequisicao(Collections.emptyList()).build()));
        List<Long> muitos = LongStream.rangeClosed(1, 101).boxed().collect(Collectors.toList());
        assertThrows(EntradaInvalidaException.class, () -> service.receberRetiradaLote(RecebimentoLoteControleChavesForm.builder()
                .idsRequisicao(muitos).build()));
        verify(repository, never()).buscarPorId(any());
    }

    // ---------------------------------------------------------------- cancelamento

    @Test
    void cancelarGuardaQuemQuandoEPorque() {
        RequisicaoChaveConsulta cancelada = aberta(5L);
        cancelada.setNmStatusRequisicao("CANCELADO");
        cancelada.setTxMotivoCancelamento("Lançada errado");
        when(repository.buscarPorId(5L)).thenReturn(aberta(5L), cancelada);
        RetiradaControleChavesDto dto = service.cancelarRetirada(5L, CancelamentoControleChavesForm.builder()
                .txMotivoCancelamento("  Lançada errado ").build());
        verify(repository).cancelarRetirada(5L, 1L, AGORA, "Lançada errado");
        assertEquals("CANCELADO", dto.getNmStatusRetiradaControle());
        assertFalse(dto.getInDadosIncompletos());
    }

    @Test
    void cancelarExigeMotivoERetiradaAberta() {
        assertThrows(EntradaInvalidaException.class, () -> service.cancelarRetirada(null, null));
        assertThrows(EntradaInvalidaException.class, () -> service.cancelarRetirada(5L, null));
        assertThrows(EntradaInvalidaException.class, () -> service.cancelarRetirada(5L,
                CancelamentoControleChavesForm.builder().txMotivoCancelamento(" ").build()));
        when(repository.buscarPorId(5L)).thenReturn(recebida(5L, 8L));
        assertThrows(EntradaInvalidaException.class, () -> service.cancelarRetirada(5L,
                CancelamentoControleChavesForm.builder().txMotivoCancelamento("erro").build()));
        verify(repository, never()).cancelarRetirada(any(), any(), any(), any());
        verify(autorizacao, times(4)).exigir(Modulo.CONTROLE_CHAVES, Acao.ADMIN);
    }

    // ---------------------------------------------------------------- configuração

    @Test
    void configuracaoSemCargosLiberaTodosComEscrita() {
        ConfiguracaoControleChavesDto dto = service.buscarConfiguracao();
        assertTrue(dto.getIdsCargosLiberadores().isEmpty());
        assertFalse(dto.getInPodeLiberar());
        assertFalse(dto.getInPodeCancelar());

        when(autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.LEITURA)).thenReturn(logado(8L, Acao.ESCRITA));
        assertTrue(service.buscarConfiguracao().getInPodeLiberar());
        when(autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.LEITURA)).thenReturn(logado(1L, Acao.ADMIN));
        assertTrue(service.buscarConfiguracao().getInPodeCancelar());
    }

    @Test
    void configuracaoComCargosConfereOCargo() {
        when(configuracao.buscar(ControleChavesServiceImpl.CHAVE_CARGOS_LIBERADORES)).thenReturn(Optional.of("4"));
        when(autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.LEITURA)).thenReturn(logado(8L, Acao.ESCRITA));
        when(repository.cargoDoUsuario(8L)).thenReturn(Optional.of(3L));
        ConfiguracaoControleChavesDto dto = service.buscarConfiguracao();
        assertEquals(List.of(4L), dto.getIdsCargosLiberadores());
        assertFalse(dto.getInPodeLiberar());
    }

    @Test
    void salvarConfiguracaoGuardaOsCargosOrdenados() {
        ConfiguracaoControleChavesDto dto = service.salvarConfiguracao(ConfiguracaoControleChavesForm.builder()
                .idsCargosLiberadores(Arrays.asList(9L, 3L, 9L, null, 0L)).build());
        verify(configuracao).salvar(ControleChavesServiceImpl.CHAVE_CARGOS_LIBERADORES, "3,9", 1L);
        assertEquals(List.of(3L, 9L), dto.getIdsCargosLiberadores());
        assertTrue(dto.getInPodeLiberar());
        assertTrue(dto.getInPodeCancelar());
    }

    @Test
    void salvarConfiguracaoVaziaVoltaATodos() {
        service.salvarConfiguracao(null);
        service.salvarConfiguracao(ConfiguracaoControleChavesForm.builder().idsCargosLiberadores(Collections.emptyList()).build());
        verify(configuracao, times(2)).remover(ControleChavesServiceImpl.CHAVE_CARGOS_LIBERADORES);
        verify(configuracao, never()).salvar(anyString(), anyString(), anyLong());
    }

    // ---------------------------------------------------------------- aviso de atraso

    @Test
    void avisaQuemLiberouUmaVezPorRetirada() {
        RequisicaoChaveConsulta atrasada = aberta(5L);
        atrasada.setDtPrevisaoDevolucao(LocalDateTime.of(2026, 12, 15, 17, 0));
        RequisicaoChaveConsulta ferramenta = aberta(6L);
        ferramenta.setNmApartamentoVistoria(null);
        ferramenta.setNmFerramenta("Furadeira");
        ferramenta.setNmPessoaRetirante(null);
        ferramenta.setDtPrevisaoDevolucao(LocalDateTime.of(2026, 12, 16, 9, 0));
        RequisicaoChaveConsulta jaAvisada = aberta(7L);
        jaAvisada.setDtPrevisaoDevolucao(LocalDateTime.of(2026, 12, 16, 9, 0));
        RequisicaoChaveConsulta semLiberador = aberta(8L);
        semLiberador.setIdUserLiberacao(null);
        semLiberador.setDtPrevisaoDevolucao(LocalDateTime.of(2026, 12, 16, 9, 0));
        when(repository.listarAtrasadasSemAviso(AGORA)).thenReturn(List.of(atrasada, ferramenta, jaAvisada, semLiberador));
        when(repository.marcarAvisoAtraso(5L, AGORA)).thenReturn(true);
        when(repository.marcarAvisoAtraso(6L, AGORA)).thenReturn(true);
        when(repository.marcarAvisoAtraso(7L, AGORA)).thenReturn(false);
        when(repository.marcarAvisoAtraso(8L, AGORA)).thenReturn(true);

        service.avisarRetiradasAtrasadas();

        verify(notificacao).chaveAtrasada(8L, 5L, "Chave atrasada: a chave do N1-01-0101",
                "Ana Lima ainda está com a chave do N1-01-0101 (RET-2026-000005). Devolução prevista para 15/12 às 17:00.");
        verify(notificacao).chaveAtrasada(eq(8L), eq(6L), eq("Chave atrasada: Furadeira"), anyString());
        verify(notificacao, never()).chaveAtrasada(any(), eq(7L), anyString(), anyString());
        verify(notificacao, never()).chaveAtrasada(any(), eq(8L), anyString(), anyString());
        verifyNoInteractions(autorizacao);
    }

    @Test
    void avisoSemNomeDoItem() {
        RequisicaoChaveConsulta semNome = aberta(5L);
        semNome.setNmApartamentoVistoria(null);
        semNome.setDtPrevisaoDevolucao(LocalDateTime.of(2026, 12, 16, 9, 0));
        when(repository.listarAtrasadasSemAviso(AGORA)).thenReturn(List.of(semNome));
        when(repository.marcarAvisoAtraso(5L, AGORA)).thenReturn(true);
        service.avisarRetiradasAtrasadas();
        verify(notificacao).chaveAtrasada(eq(8L), eq(5L), eq("Chave atrasada: a chave"), anyString());
    }

    @Test
    void falhaNoAvisoNaoDerrubaARotina() {
        when(repository.listarAtrasadasSemAviso(any())).thenThrow(new IllegalStateException("banco fora"));
        service.avisarRetiradasAtrasadas();
        verifyNoInteractions(notificacao);
    }

    @Test
    void paginacaoDosItensRespeitaOMaximo() {
        when(repository.listarFerramentas(anyString(), any(), anyInt(), anyLong())).thenReturn(Collections.emptyList());
        service.listarFerramentas(null, null, 1000, 1);
        verify(repository).listarFerramentas("", null, ControleChavesServiceImpl.MAX_POR_PAGINA, 100L);
    }
}
