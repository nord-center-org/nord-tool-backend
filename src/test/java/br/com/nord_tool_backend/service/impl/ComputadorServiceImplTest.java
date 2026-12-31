package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.ComputadorDto;
import br.com.nord_tool_backend.dto.ComputadorListaDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.ComputadorComandoForm;
import br.com.nord_tool_backend.form.ComputadorPresencaForm;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ComputadorServiceImplTest {

    private static final Instant INICIO = Instant.parse("2026-12-31T12:00:00Z");
    private AutorizacaoService autorizacao;
    private RelogioAjustavel relogio;
    private ComputadorServiceImpl service;

    @BeforeEach
    void setUp() {
        autorizacao = mock(AutorizacaoService.class);
        logar(7L);
        relogio = new RelogioAjustavel(INICIO);
        service = new ComputadorServiceImpl(autorizacao, relogio, "1.2.0");
    }

    @Test
    void semSinalListaVaziaComAVersaoMinima() {
        ComputadorListaDto lista = service.listar();
        assertEquals("1.2.0", lista.getCdVersaoMinima());
        assertTrue(lista.getComputadores().isEmpty());
    }

    @Test
    void sinalApareceOnlineNaLista() {
        ComputadorDto dto = service.registrarPresenca(form("aparelho-lugia", "1.2.0"));
        assertTrue(dto.isInOnline());
        assertFalse(dto.isInAbaixoDaMinima());
        assertEquals("Lugia", dto.getNmAparelho());
        ComputadorListaDto lista = service.listar();
        assertEquals(1, lista.getComputadores().size());
        assertEquals(INICIO, lista.getComputadores().get(0).getDhUltimaPresenca());
    }

    @Test
    void versaoAbaixoDaMinimaPedeAtualizacao() {
        assertTrue(service.registrarPresenca(form("aparelho-lugia", "1.1.9")).isInAbaixoDaMinima());
        assertFalse(service.registrarPresenca(form("aparelho-lugia", "1.10.0")).isInAbaixoDaMinima());
        assertFalse(service.registrarPresenca(form("aparelho-lugia", "2.0.0")).isInAbaixoDaMinima());
    }

    @Test
    void depoisDeDoisMinutosSemSinalFicaOffline() {
        service.registrarPresenca(form("aparelho-lugia", "1.2.0"));
        relogio.avancar(Duration.ofMinutes(2));
        assertTrue(service.listar().getComputadores().get(0).isInOnline());
        relogio.avancar(Duration.ofSeconds(1));
        assertFalse(service.listar().getComputadores().get(0).isInOnline());
    }

    @Test
    void depoisDeTrintaDiasOAparelhoSomeDaLista() {
        service.registrarPresenca(form("aparelho-lugia", "1.2.0"));
        relogio.avancar(Duration.ofDays(30).plusSeconds(1));
        assertTrue(service.listar().getComputadores().isEmpty());
    }

    @Test
    void mesmoAparelhoNaoDuplicaEOMaisRecenteVemPrimeiro() {
        service.registrarPresenca(form("aparelho-lugia", "1.2.0"));
        relogio.avancar(Duration.ofMinutes(1));
        service.registrarPresenca(form("aparelho-notebook", "1.2.0"));
        relogio.avancar(Duration.ofMinutes(1));
        service.registrarPresenca(form("aparelho-lugia", "1.2.1"));
        ComputadorListaDto lista = service.listar();
        assertEquals(2, lista.getComputadores().size());
        assertEquals("aparelho-lugia", lista.getComputadores().get(0).getCdAparelho());
        assertEquals("1.2.1", lista.getComputadores().get(0).getCdVersao());
    }

    @Test
    void cadaPessoaVeSoOsSeus() {
        service.registrarPresenca(form("aparelho-lugia", "1.2.0"));
        logar(8L);
        assertTrue(service.listar().getComputadores().isEmpty());
    }

    @Test
    void limiteDeDezComputadores() {
        for (int i = 0; i < ComputadorServiceImpl.MAX_APARELHOS; i++) service.registrarPresenca(form("aparelho-" + i + "xxxx", "1.2.0"));
        assertThrows(EntradaInvalidaException.class, () -> service.registrarPresenca(form("aparelho-novo", "1.2.0")));
        service.registrarPresenca(form("aparelho-0xxxx", "1.2.1"));
    }

    @Test
    void versaoInvalidaERecusada() {
        assertThrows(EntradaInvalidaException.class, () -> service.registrarPresenca(form("aparelho-lugia", "1.2")));
        assertThrows(EntradaInvalidaException.class, () -> service.registrarPresenca(form("aparelho-lugia", null)));
    }

    @Test
    void versaoMinimaMalConfiguradaVoltaParaZero() {
        ComputadorServiceImpl s = new ComputadorServiceImpl(autorizacao, relogio, "um ponto dois");
        assertEquals("0.0.0", s.listar().getCdVersaoMinima());
        assertFalse(s.registrarPresenca(form("aparelho-lugia", "0.0.1")).isInAbaixoDaMinima());
        assertEquals("0.0.0", new ComputadorServiceImpl(autorizacao, relogio, null).listar().getCdVersaoMinima());
    }

    @Test
    void comandoPedidoChegaNoProximoSinalUmaVezSo() {
        service.registrarPresenca(form("aparelho-lugia", "1.2.0"));
        ComputadorDto pedido = service.pedirComando("aparelho-lugia", comando("MOSTRAR_NORDTOOL"));
        assertEquals(List.of("MOSTRAR_NORDTOOL"), pedido.getCdComandos());
        assertEquals(List.of("MOSTRAR_NORDTOOL"), service.listar().getComputadores().get(0).getCdComandos());
        assertEquals(List.of("MOSTRAR_NORDTOOL"), service.registrarPresenca(form("aparelho-lugia", "1.2.0")).getCdComandos());
        assertTrue(service.registrarPresenca(form("aparelho-lugia", "1.2.0")).getCdComandos().isEmpty());
        assertTrue(service.listar().getComputadores().get(0).getCdComandos().isEmpty());
    }

    @Test
    void mesmoComandoRepetidoNaoDuplica() {
        service.registrarPresenca(form("aparelho-lugia", "1.2.0"));
        service.pedirComando("aparelho-lugia", comando("MOSTRAR_NORDTOOL"));
        assertEquals(1, service.pedirComando("aparelho-lugia", comando(" MOSTRAR_NORDTOOL ")).getCdComandos().size());
    }

    @Test
    void comandoVencidoNaoEEntregue() {
        service.registrarPresenca(form("aparelho-lugia", "1.2.0"));
        service.pedirComando("aparelho-lugia", comando("MOSTRAR_NORDTOOL"));
        relogio.avancar(Duration.ofMinutes(2).plusSeconds(1));
        assertTrue(service.listar().getComputadores().get(0).getCdComandos().isEmpty());
        assertTrue(service.registrarPresenca(form("aparelho-lugia", "1.2.0")).getCdComandos().isEmpty());
    }

    @Test
    void comandoForaDaListaERecusado() {
        service.registrarPresenca(form("aparelho-lugia", "1.2.0"));
        assertThrows(EntradaInvalidaException.class, () -> service.pedirComando("aparelho-lugia", comando("DESLIGAR")));
        assertThrows(EntradaInvalidaException.class, () -> service.pedirComando("aparelho-lugia", comando(null)));
    }

    @Test
    void comandoParaComputadorDeOutraPessoaOuOfflineERecusado() {
        service.registrarPresenca(form("aparelho-lugia", "1.2.0"));
        assertThrows(NaoEncontradoException.class, () -> service.pedirComando("aparelho-outro", comando("MOSTRAR_NORDTOOL")));
        logar(8L);
        assertThrows(NaoEncontradoException.class, () -> service.pedirComando("aparelho-lugia", comando("MOSTRAR_NORDTOOL")));
        logar(7L);
        relogio.avancar(Duration.ofMinutes(3));
        assertThrows(NegocioException.class, () -> service.pedirComando("aparelho-lugia", comando("MOSTRAR_NORDTOOL")));
    }

    @Test
    void comandoDeUmaPessoaNaoChegaNoMesmoAparelhoDeOutra() {
        service.registrarPresenca(form("aparelho-lugia", "1.2.0"));
        service.pedirComando("aparelho-lugia", comando("MOSTRAR_NORDTOOL"));
        logar(8L);
        assertTrue(service.registrarPresenca(form("aparelho-lugia", "1.2.0")).getCdComandos().isEmpty());
    }

    private static ComputadorComandoForm comando(String c) {
        ComputadorComandoForm f = new ComputadorComandoForm();
        f.setCdComando(c);
        return f;
    }

    private void logar(Long id) {
        when(autorizacao.exigirAutenticado()).thenReturn(new UsuarioAutenticado(id, "eu@obra.com", "USUARIO",
                Collections.emptyMap(), 0, INICIO));
    }

    private static ComputadorPresencaForm form(String aparelho, String versao) {
        ComputadorPresencaForm f = new ComputadorPresencaForm();
        f.setCdAparelho(aparelho);
        f.setNmAparelho(" Lugia ");
        f.setCdVersao(versao);
        f.setCdPlataforma("exe");
        return f;
    }

    /** Relógio que o teste avança à mão. */
    private static final class RelogioAjustavel extends Clock {
        private Instant agora;

        RelogioAjustavel(Instant inicio) { this.agora = inicio; }

        void avancar(Duration d) { agora = agora.plus(d); }

        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return agora; }
    }
}
