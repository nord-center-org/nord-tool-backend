package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.DrumcamVozSalaDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.websocket.CanalSala;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DrumcamVozServiceImplTest {

    private static final class Relogio extends Clock {
        private Instant agora = Instant.parse("2026-11-23T03:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return agora;
        }

        void andar(Duration d) {
            agora = agora.plus(d);
        }
    }

    private static final class Canal implements CanalSala {
        private final String id;
        private final List<String> recebidas = new ArrayList<>();
        private String fechadoPor;

        Canal(String id) {
            this.id = id;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public void enviar(String json) {
            recebidas.add(json);
        }

        @Override
        public void fechar(String motivo) {
            fechadoPor = motivo;
        }
    }

    private final ObjectMapper mapper = new JsonMapper();
    private Relogio relogio;
    private DrumcamVozServiceImpl service;
    private long usuarioAtual = 1L;
    private int seq;

    private final GamesBanimentoVerificador banimentos = mock(GamesBanimentoVerificador.class);

    @BeforeEach
    void setUp() {
        AutorizacaoService autorizacao = mock(AutorizacaoService.class);
        when(autorizacao.exigir(Modulo.REPERTORIO, Acao.LEITURA)).thenAnswer(i -> new UsuarioAutenticado(usuarioAtual, "u@obra.com", "USUARIO",
            Collections.emptyMap(), 0, Instant.now()));
        relogio = new Relogio();
        service = new DrumcamVozServiceImpl(autorizacao, mapper, relogio, new SecureRandom(), banimentos);
    }

    private Canal abrir(String bilhete) {
        Canal c = new Canal("c" + (++seq));
        service.conectar(bilhete, c);
        return c;
    }

    private Canal entrar(long usuario, String codigo, String nome) {
        usuarioAtual = usuario;
        return abrir(service.entrar(codigo, nome, null).getBilhete());
    }

    private JsonNode ultima(Canal c) throws Exception {
        return mapper.readTree(c.recebidas.get(c.recebidas.size() - 1));
    }

    private String eu(Canal c) throws Exception {
        return ultima(c).path("eu").asString();
    }

    @Test
    void criarDevolveCodigoCurtoEBilheteDeUsoUnico() throws Exception {
        DrumcamVozSalaDto sala = service.criar("Nick");
        assertTrue(sala.getCodigo().matches("^[A-Z0-9]{6}$"), sala.getCodigo());
        assertNotNull(sala.getBilhete());
        Canal um = abrir(sala.getBilhete());
        assertNull(um.fechadoPor);
        JsonNode roster = ultima(um);
        assertEquals("roster", roster.path("t").asString());
        assertEquals(1, roster.path("participantes").size());
        assertEquals("Nick", roster.path("participantes").get(0).path("nome").asString());
        assertEquals(roster.path("eu").asString(), roster.path("participantes").get(0).path("id").asString());
        assertTrue(roster.path("participantes").get(0).path("conectado").asBoolean());
        Canal dois = abrir(sala.getBilhete());
        assertNotNull(dois.fechadoPor, "o bilhete não serve duas vezes");
        assertEquals("erro", ultima(dois).path("t").asString());
        assertNotNull(abrir(null).fechadoPor);
        assertNotNull(abrir("inventado").fechadoPor);
    }

    @Test
    void banimentoVigenteRecusaCriarEEntrarNaVoz() {
        DrumcamVozSalaDto sala = service.criar("Nick");
        usuarioAtual = 2L;
        org.mockito.Mockito.doThrow(new br.com.nord_tool_backend.exception.AcessoNegadoException("Banido."))
                .when(banimentos).exigirSemBanimento(2L);
        assertThrows(br.com.nord_tool_backend.exception.AcessoNegadoException.class, () -> service.criar("Outra"));
        assertThrows(br.com.nord_tool_backend.exception.AcessoNegadoException.class,
                () -> service.entrar(sala.getCodigo(), "Duda", null));
    }

    @Test
    void banimentoQueComecaDepoisDoIngressoBarraAAdmissaoNaVozSemDerrubarQuemJaEsta() throws Exception {
        DrumcamVozSalaDto sala = service.criar("Nick");
        Canal dono = abrir(sala.getBilhete());
        usuarioAtual = 2L;
        DrumcamVozSalaDto ingresso = service.entrar(sala.getCodigo(), "Duda", null);
        org.mockito.Mockito.when(banimentos.bloqueio(2L)).thenReturn(java.util.Optional.of("Banido."));
        assertEquals("Banido.", abrir(ingresso.getBilhete()).fechadoPor);
        assertNull(dono.fechadoPor);        org.mockito.Mockito.verify(banimentos).registrarParticipacao(org.mockito.ArgumentMatchers.eq("SALA_VOZ"), org.mockito.ArgumentMatchers.eq(sala.getCodigo()), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(1L));
        org.mockito.Mockito.verify(banimentos, org.mockito.Mockito.never()).registrarParticipacao(org.mockito.ArgumentMatchers.eq("SALA_VOZ"), org.mockito.ArgumentMatchers.eq(sala.getCodigo()), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(2L));
    }

    @Test
    void bilheteVencidoNaoAbre() {
        DrumcamVozSalaDto sala = service.criar(null);
        relogio.andar(Duration.ofSeconds(61));
        assertNotNull(abrir(sala.getBilhete()).fechadoPor);
    }

    @Test
    void entrarPeloCodigoAvisaTodosComOProprioId() throws Exception {
        DrumcamVozSalaDto sala = service.criar("Ana");
        Canal ana = abrir(sala.getBilhete());
        Canal beto = entrar(2L, sala.getCodigo().toLowerCase(), "Beto <b>");
        JsonNode rAna = ultima(ana);
        JsonNode rBeto = ultima(beto);
        assertEquals(2, rAna.path("participantes").size());
        assertEquals(2, rBeto.path("participantes").size());
        assertNotEquals(rAna.path("eu").asString(), rBeto.path("eu").asString());
        assertEquals("Beto b", rBeto.path("participantes").get(1).path("nome").asString(), "nome sem < >");
        assertThrows(NaoEncontradoException.class, () -> service.entrar("ZZZZZZ", "x", null));
    }

    @Test
    void sinalSoVaiParaQuemEstaNaMesmaSala() throws Exception {
        DrumcamVozSalaDto s1 = service.criar("Ana");
        Canal ana = abrir(s1.getBilhete());
        Canal beto = entrar(2L, s1.getCodigo(), "Beto");
        usuarioAtual = 3L;
        DrumcamVozSalaDto s2 = service.criar("Caio");
        Canal caio = abrir(s2.getBilhete());
        String idBeto = eu(beto);
        String idAna = eu(ana);
        String idCaio = eu(caio);

        service.receber(ana, "{\"t\":\"sinal\",\"para\":\"" + idBeto + "\",\"dados\":{\"tipo\":\"oferta\",\"sdp\":\"v=0\"}}");
        JsonNode m = ultima(beto);
        assertEquals("sinal", m.path("t").asString());
        assertEquals(idAna, m.path("de").asString());
        assertEquals("oferta", m.path("dados").path("tipo").asString());
        assertFalse(m.has("para"));

        int antes = caio.recebidas.size();
        service.receber(ana, "{\"t\":\"sinal\",\"para\":\"" + idCaio + "\",\"dados\":{\"tipo\":\"ice\"}}");
        assertEquals(antes, caio.recebidas.size(), "outra sala não recebe");
        int antesAna = ana.recebidas.size();
        service.receber(ana, "{\"t\":\"sinal\",\"para\":\"" + idAna + "\",\"dados\":{\"tipo\":\"ice\"}}");
        service.receber(ana, "{\"t\":\"sinal\",\"para\":\"" + idBeto + "\",\"dados\":\"texto\"}");
        service.receber(ana, "não é json");
        service.receber(ana, "{\"t\":\"ping\"}");
        assertEquals(antesAna, ana.recebidas.size());
    }

    @Test
    void mensagemGrandeDemaisFechaEExcessoPorSegundoEDescartado() throws Exception {
        DrumcamVozSalaDto s = service.criar("Ana");
        Canal ana = abrir(s.getBilhete());
        Canal beto = entrar(2L, s.getCodigo(), "Beto");
        String idBeto = eu(beto);
        int antes = beto.recebidas.size();
        String sinal = "{\"t\":\"sinal\",\"para\":\"" + idBeto + "\",\"dados\":{\"tipo\":\"ice\"}}";
        for (int i = 0; i < DrumcamVozServiceImpl.MAX_POR_SEGUNDO + 30; i++) service.receber(ana, sinal);
        assertEquals(antes + DrumcamVozServiceImpl.MAX_POR_SEGUNDO, beto.recebidas.size());
        StringBuilder grande = new StringBuilder();
        while (grande.length() <= DrumcamVozServiceImpl.MAX_SINAL) grande.append("xxxxxxxxxx");
        service.receber(ana, grande.toString());
        assertNotNull(ana.fechadoPor);
    }

    @Test
    void salaCheiaRecusaONono() {
        DrumcamVozSalaDto s = service.criar("1");
        abrir(s.getBilhete());
        for (long u = 2; u <= DrumcamVozServiceImpl.MAX_PARTICIPANTES; u++) assertNull(entrar(u, s.getCodigo(), "p" + u).fechadoPor);
        usuarioAtual = 99L;
        assertThrows(EntradaInvalidaException.class, () -> service.entrar(s.getCodigo(), "nono", null));
    }

    @Test
    void bilhetesEmitidosAntesDeEncherNaoPassamDoLimite() {
        DrumcamVozSalaDto s = service.criar("1");
        abrir(s.getBilhete());
        List<String> bilhetes = new ArrayList<>();
        for (long u = 2; u <= DrumcamVozServiceImpl.MAX_PARTICIPANTES + 1; u++) {
            usuarioAtual = u;
            bilhetes.add(service.entrar(s.getCodigo(), "p" + u, null).getBilhete());
        }
        int recusados = 0;
        for (String b : bilhetes) if (abrir(b).fechadoPor != null) recusados++;
        assertEquals(1, recusados);
    }

    @Test
    void quedaMarcaDesconectadoERetomarMantemOId() throws Exception {
        DrumcamVozSalaDto s = service.criar("Ana");
        Canal ana = abrir(s.getBilhete());
        Canal beto = entrar(2L, s.getCodigo(), "Beto");
        String idBeto = eu(beto);
        service.desconectar(beto);
        JsonNode r = ultima(ana);
        assertEquals(2, r.path("participantes").size());
        assertFalse(r.path("participantes").get(1).path("conectado").asBoolean());

        usuarioAtual = 2L;
        Canal volta = abrir(service.entrar(s.getCodigo(), "Beto", idBeto).getBilhete());
        assertEquals(idBeto, eu(volta), "voltou com o mesmo id");
        assertTrue(ultima(ana).path("participantes").get(1).path("conectado").asBoolean());

        // Outra pessoa não pode assumir o id de alguém.
        usuarioAtual = 3L;
        Canal intruso = abrir(service.entrar(s.getCodigo(), "Caio", idBeto).getBilhete());
        assertNotEquals(idBeto, eu(intruso));
    }

    @Test
    void retomarComAConexaoAntigaAbertaFechaAAntiga() throws Exception {
        DrumcamVozSalaDto s = service.criar("Ana");
        Canal ana = abrir(s.getBilhete());
        String idAna = eu(ana);
        Canal nova = abrir(service.entrar(s.getCodigo(), "Ana", idAna).getBilhete());
        assertNotNull(ana.fechadoPor);
        assertEquals(idAna, eu(nova));
        service.desconectar(ana); // o aviso de queda da antiga chega depois e não derruba a nova
        assertEquals(1, ultima(nova).path("participantes").size());
        assertTrue(ultima(nova).path("participantes").get(0).path("conectado").asBoolean());
    }

    @Test
    void quemNaoVoltaSaiDaListaESalaVaziaEncerra() throws Exception {
        DrumcamVozSalaDto s = service.criar("Ana");
        Canal ana = abrir(s.getBilhete());
        Canal beto = entrar(2L, s.getCodigo(), "Beto");
        service.desconectar(beto);
        relogio.andar(DrumcamVozServiceImpl.TOLERANCIA_QUEDA.plusSeconds(1));
        service.limpar();
        assertEquals(1, ultima(ana).path("participantes").size());

        service.desconectar(ana);
        relogio.andar(Duration.ofSeconds(30));
        service.limpar();
        usuarioAtual = 1L;
        assertNotNull(service.entrar(s.getCodigo(), "Ana", null), "sala vazia ainda aceita a volta por um tempo");
        relogio.andar(DrumcamVozServiceImpl.TOLERANCIA_SALA_VAZIA);
        service.limpar();
        assertThrows(NaoEncontradoException.class, () -> service.entrar(s.getCodigo(), "Ana", null));
    }

    @Test
    void sairTiraDaListaNaHora() throws Exception {
        DrumcamVozSalaDto s = service.criar("Ana");
        Canal ana = abrir(s.getBilhete());
        Canal beto = entrar(2L, s.getCodigo(), "Beto");
        service.receber(beto, "{\"t\":\"sair\"}");
        assertEquals(1, ultima(ana).path("participantes").size());
        int antes = ana.recebidas.size();
        service.desconectar(beto); // o fechamento do socket depois não muda nada
        assertEquals(antes, ana.recebidas.size());
    }

    @Test
    void limiteDeSalasPorPessoa() {
        for (int i = 0; i < DrumcamVozServiceImpl.MAX_SALAS_POR_PESSOA; i++) service.criar("x");
        assertThrows(EntradaInvalidaException.class, () -> service.criar("x"));
        usuarioAtual = 2L;
        assertNotNull(service.criar("y"));
    }

    @Test
    void normalizaCodigo() {
        assertEquals("AB12CD", DrumcamVozServiceImpl.normalizar(" ab-12 cd "));
        assertEquals("", DrumcamVozServiceImpl.normalizar(null));
    }
    @Test
    void listaSomenteSalasPublicadasComGenteConectada() throws Exception {
        DrumcamVozSalaDto antiga = service.criar("Músico");
        abrir(antiga.getBilhete());
        DrumcamVozSalaDto listada = service.criar("Músico", "Reunião de ensaio", true);
        assertTrue(service.abertas().isEmpty());
        Canal anfitriao = abrir(listada.getBilhete());
        usuarioAtual = 2L;
        var salas = service.abertas();
        assertEquals(1, salas.size());
        assertEquals("Reunião de ensaio", salas.get(0).getTitulo());
        assertEquals(1, salas.get(0).getOcupantes());
        assertEquals(8, salas.get(0).getCapacidade());
        assertFalse(mapper.writeValueAsString(salas).contains("bilhete"));
        Canal visitante = entrar(2, salas.get(0).getCodigo(), "Visitante");
        assertNull(visitante.fechadoPor);
        assertEquals(2, service.abertas().get(0).getOcupantes());
        service.desconectar(anfitriao);
        service.desconectar(visitante);
        assertTrue(service.abertas().isEmpty());
    }

    @Test
    void marcaSalaLotadaSemEntregarBilhetePelaLista() {
        DrumcamVozSalaDto s = service.criar("Músico", "", true);
        abrir(s.getBilhete());
        for (int i = 2; i <= 8; i++) entrar(i, s.getCodigo(), "Visitante");
        assertEquals("Sala de voz", service.abertas().get(0).getTitulo());
        assertTrue(service.abertas().get(0).isLotada());
        assertThrows(EntradaInvalidaException.class, () -> service.entrar(s.getCodigo(), "Extra", null));
    }
}
