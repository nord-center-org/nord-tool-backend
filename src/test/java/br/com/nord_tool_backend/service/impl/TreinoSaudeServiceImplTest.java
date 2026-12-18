package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.DietaPratoDto;
import br.com.nord_tool_backend.dto.MedidaCorporalDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.DietaItemForm;
import br.com.nord_tool_backend.form.DietaPerfilForm;
import br.com.nord_tool_backend.form.DietaPratoForm;
import br.com.nord_tool_backend.form.MedidaCorporalForm;
import br.com.nord_tool_backend.repository.TreinoSaudeRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TreinoSaudeServiceImplTest {

    private static final Long EU = 7L;

    private TreinoSaudeRepository repository;
    private AutorizacaoService autorizacao;
    private TreinoSaudeServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(TreinoSaudeRepository.class);
        autorizacao = mock(AutorizacaoService.class);
        UsuarioAutenticado u = mock(UsuarioAutenticado.class);
        when(u.getId()).thenReturn(EU);
        when(autorizacao.exigir(any(Modulo.class), any(Acao.class))).thenReturn(u);
        service = new TreinoSaudeServiceImpl(repository, autorizacao, new JsonMapper());
    }

    private static DietaItemForm item(String nome, String kcal) {
        DietaItemForm i = new DietaItemForm();
        i.setNmAlimento(nome);
        i.setNrQuantidadeG(new BigDecimal("100"));
        i.setNrKcal(new BigDecimal(kcal));
        i.setNrProteinaG(new BigDecimal("31"));
        return i;
    }

    private static DietaPratoForm prato(String nome, DietaItemForm... itens) {
        DietaPratoForm f = new DietaPratoForm();
        f.setNmPrato(nome);
        f.setDtPrato(LocalDate.of(2026, 12, 3));
        f.setItens(new java.util.ArrayList<>(List.of(itens)));
        return f;
    }

    @Test
    void perfilGravaComoJsonEVoltaIgual() {
        DietaPerfilForm p = new DietaPerfilForm();
        p.setNrPesoKg(new BigDecimal("80.5"));
        p.setNrAlturaCm(178);
        p.setNrIdade(30);
        p.setCdSexo("M");
        p.setNrDiasTreino(4);
        p.setCdAtividade("moderado");
        service.salvarPerfil(p);
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(repository).salvarPerfil(eq(EU), json.capture());
        verify(autorizacao).exigir(Modulo.TREINOS, Acao.ESCRITA);

        when(repository.buscarPerfil(EU)).thenReturn(Optional.of(json.getValue()));
        DietaPerfilForm lido = service.perfil();
        assertEquals(new BigDecimal("80.5"), lido.getNrPesoKg());
        assertEquals("moderado", lido.getCdAtividade());
        assertNull(lido.getNrMetaKcal());
    }

    @Test
    void semPerfilOuPerfilEstragadoVoltaNulo() {
        when(repository.buscarPerfil(EU)).thenReturn(Optional.empty());
        assertNull(service.perfil());
        when(repository.buscarPerfil(EU)).thenReturn(Optional.of("{estragado"));
        assertNull(service.perfil());
    }

    @Test
    void pratoGuardaOsItensEmJsonEDevolveALista() {
        when(repository.inserirPrato(eq(EU), any(), anyString(), anyString())).thenReturn(5L);
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        DietaPratoDto gravado = new DietaPratoDto();
        gravado.setId(5L);
        gravado.setNmPrato("Almoço");
        when(repository.buscarPrato(EU, 5L)).thenAnswer(inv -> {
            verify(repository).inserirPrato(eq(EU), eq(LocalDate.of(2026, 12, 3)), eq("Almoço"), json.capture());
            gravado.setTxItens(json.getValue());
            return Optional.of(gravado);
        });
        DietaPratoDto p = service.criarPrato(prato("  Almoço ", item(" Frango ", "165"), item("Arroz", "130")));
        assertEquals(2, p.getItens().size());
        assertEquals("Frango", p.getItens().get(0).getNmAlimento());
        assertEquals(new BigDecimal("165"), p.getItens().get(0).getNrKcal());
        assertNull(p.getTxItens());
    }

    @Test
    void pratoSemDataOuSemAlimentoEhRecusado() {
        DietaPratoForm semData = prato("Jantar", item("Ovo", "70"));
        semData.setDtPrato(null);
        assertThrows(EntradaInvalidaException.class, () -> service.criarPrato(semData));
        assertThrows(EntradaInvalidaException.class, () -> service.criarPrato(prato("Jantar")));
        verify(repository, never()).inserirPrato(any(), any(), any(), any());
    }

    @Test
    void periodoDePratosPadraoEhHojeELimitado() {
        when(repository.listarPratos(eq(EU), any(), any())).thenReturn(Collections.emptyList());
        service.pratos(null, null);
        LocalDate hoje = LocalDate.now(TreinoSaudeServiceImpl.FUSO);
        verify(repository).listarPratos(EU, hoje, hoje);
        assertThrows(EntradaInvalidaException.class, () -> service.pratos(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 6, 1)));
        assertThrows(EntradaInvalidaException.class, () -> service.pratos(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 1, 1)));
    }

    @Test
    void itensEstragadosNoBancoViramListaVazia() {
        DietaPratoDto p = new DietaPratoDto();
        p.setId(1L);
        p.setTxItens("[nao é json");
        when(repository.listarPratos(eq(EU), any(), any())).thenReturn(List.of(p));
        assertTrue(service.pratos(null, null).get(0).getItens().isEmpty());
    }

    @Test
    void excluirOuAlterarDeOutroDonoDaNaoEncontrado() {
        when(repository.excluirPrato(EU, 9L)).thenReturn(0);
        assertThrows(NaoEncontradoException.class, () -> service.excluirPrato(9L));
        when(repository.alterarReceita(eq(EU), eq(9L), anyString(), anyString())).thenReturn(0);
        assertThrows(NaoEncontradoException.class, () -> service.alterarReceita(9L, prato("Shake", item("Whey", "120"))));
        when(repository.excluirMedida(EU, 9L)).thenReturn(0);
        assertThrows(NaoEncontradoException.class, () -> service.excluirMedida(9L));
    }

    @Test
    void medidaPrecisaDeAlgumValorEDataQueNaoSejaFutura() {
        MedidaCorporalForm vazia = new MedidaCorporalForm();
        vazia.setDtMedida(LocalDate.of(2026, 12, 1));
        assertThrows(EntradaInvalidaException.class, () -> service.salvarMedida(vazia));

        MedidaCorporalForm futura = new MedidaCorporalForm();
        futura.setDtMedida(LocalDate.now(TreinoSaudeServiceImpl.FUSO).plusDays(1));
        futura.setNrPesoKg(new BigDecimal("80"));
        assertThrows(EntradaInvalidaException.class, () -> service.salvarMedida(futura));
        verify(repository, never()).salvarMedida(any(), any());

        MedidaCorporalForm ok = new MedidaCorporalForm();
        ok.setDtMedida(LocalDate.of(2026, 12, 1));
        ok.setNrCinturaCm(new BigDecimal("85"));
        ok.setTxObservacao("   ");
        MedidaCorporalDto dto = new MedidaCorporalDto();
        dto.setId(3L);
        when(repository.salvarMedida(EU, ok)).thenReturn(3L);
        when(repository.listarMedidas(EU, 3L)).thenReturn(List.of(dto));
        assertEquals(3L, service.salvarMedida(ok).getId());
        assertNull(ok.getTxObservacao());
    }

    @Test
    void verExigeLeitura() {
        when(repository.listarMedidas(EU, null)).thenReturn(Collections.emptyList());
        service.medidas();
        verify(autorizacao).exigir(Modulo.TREINOS, Acao.LEITURA);
    }
}
