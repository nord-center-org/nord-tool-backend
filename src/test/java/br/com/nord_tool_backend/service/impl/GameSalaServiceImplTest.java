package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.AvatarDto;
import br.com.nord_tool_backend.dto.GameSalaDto;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.repository.AvatarRepository;
import br.com.nord_tool_backend.repository.GameBibliotecaRepository;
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
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Base64;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GameSalaServiceImplTest {

    /** Relógio que o teste empurra. */
    private static final class Relogio extends Clock {
        private Instant agora = Instant.parse("2026-11-21T18:00:00Z");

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

    /** Conexão falsa que guarda o que recebeu. */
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
    private AutorizacaoService autorizacao;
    private Relogio relogio;
    private GameSalaServiceImpl service;
    private long usuarioAtual;
    private AvatarRepository avatares;
    private GameBibliotecaRepository biblioteca;
    private static final String ROM = "a".repeat(64), MOTOR = "b".repeat(64);
    private static final java.util.UUID CARTUCHO = java.util.UUID.fromString("12345678-1234-4234-9234-123456789abc");

    private final GamesBanimentoVerificador banimentos = mock(GamesBanimentoVerificador.class);

    @BeforeEach
    void setUp() {
        autorizacao = mock(AutorizacaoService.class);
        when(autorizacao.exigir(Modulo.GAMES, Acao.LEITURA)).thenAnswer(i -> new UsuarioAutenticado(usuarioAtual, "u@obra.com", "USUARIO",
                Collections.emptyMap(), 0, Instant.now()));
        when(autorizacao.exigir(Modulo.GAMES_EMULACAO, Acao.LEITURA)).thenAnswer(i -> new UsuarioAutenticado(usuarioAtual, "u@obra.com", "USUARIO",
                Collections.emptyMap(), 0, Instant.now()));
        avatares = mock(AvatarRepository.class);
        biblioteca = mock(GameBibliotecaRepository.class);
        when(avatares.buscar(anyLong())).thenAnswer(i -> {
            Long id = i.getArgument(0);
            if (id == 99L) return Optional.empty();
            AvatarDto a = new AvatarDto();
            a.setIdUsuario(id);
            a.setNmNome("Pessoa " + id);
            a.setDsConfig("{\"pele\":" + id + "}");
            return Optional.of(a);
        });
        relogio = new Relogio();
        service = new GameSalaServiceImpl(autorizacao, avatares, mapper, relogio, new SecureRandom(), biblioteca, false, banimentos);
    }

    private <T> T como(long usuario, java.util.function.Supplier<T> acao) {
        usuarioAtual = usuario;
        return acao.get();
    }

    private JsonNode ultima(Canal c) throws Exception {
        return mapper.readTree(c.recebidas.get(c.recebidas.size() - 1));
    }

    private Canal conectar(GameSalaDto ingresso, String id) {
        Canal c = new Canal(id);
        service.conectar(ingresso.getBilhete(), c);
        return c;
    }

    @Test
    void criarDaVagaZeroECodigoSemLetrasAmbiguas() {
        GameSalaDto s = como(1, () -> service.criar("bombas"));
        verify(autorizacao).exigir(Modulo.GAMES, Acao.LEITURA);
        assertEquals(0, s.getVaga());
        assertTrue(s.isAnfitriao());
        assertEquals("bombas", s.getJogo());
        assertTrue(s.getCodigo().matches("^[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{4}$"));
        assertTrue(s.getBilhete().length() >= 40);
        assertThrows(EntradaInvalidaException.class, () -> service.criar("Bombas!"));
        assertThrows(EntradaInvalidaException.class, () -> service.criar(null));
    }

    @Test
    void abrirOutraSalaFechaAAnterior() throws Exception {
        GameSalaDto a = como(1, () -> service.criar("bombas"));
        Canal tela = conectar(a, "t1");
        como(1, () -> service.criar("bombas"));
        assertEquals(1, service.salasAbertas());
        assertEquals("fechada", ultima(tela).path("t").asString());
        assertEquals("Quem hospeda abriu outra sala", tela.fechadoPor);
    }

    @Test
    void entrarDaAProximaVagaEAMesmaPessoaVoltaParaElaComCodigoEmMinusculas() throws Exception {
        GameSalaDto sala = como(1, () -> service.criar("bombas"));
        Canal tela = conectar(sala, "t");
        GameSalaDto p2 = como(2, () -> service.entrar(sala.getCodigo().toLowerCase()));
        assertEquals(1, p2.getVaga());
        assertFalse(p2.isAnfitriao());
        JsonNode lista = ultima(tela);
        assertEquals("jogadores", lista.path("t").asString());
        assertEquals("Pessoa 2", lista.path("jogadores").get(1).path("nome").asString());
        assertFalse(lista.path("jogadores").get(1).path("conectado").asBoolean());
        GameSalaDto volta = como(2, () -> service.entrar(" " + sala.getCodigo() + " "));
        assertEquals(1, volta.getVaga());
        assertNotEquals(p2.getBilhete(), volta.getBilhete());
        GameSalaDto anfitriaoVolta = como(1, () -> service.entrar(sala.getCodigo()));
        assertEquals(0, anfitriaoVolta.getVaga());
        assertTrue(anfitriaoVolta.isAnfitriao());
    }

    @Test
    void salaCheiaComOitoECodigoErrado() {
        GameSalaDto sala = como(1, () -> service.criar("bombas"));
        for (long u = 2; u <= 8; u++) como(u, () -> service.entrar(sala.getCodigo()));
        assertThrows(ConflitoException.class, () -> como(9, () -> service.entrar(sala.getCodigo())));
        assertThrows(EntradaInvalidaException.class, () -> service.entrar("AB"));
        assertThrows(EntradaInvalidaException.class, () -> service.entrar(null));
        assertThrows(NaoEncontradoException.class, () -> service.entrar("ZZZZ".equals(sala.getCodigo()) ? "YYYY" : "ZZZZ"));
    }

    @Test
    void espectadorSoQuandoPedeEFicaForaDaListaDeJogadores() throws Exception {
        GameSalaDto sala = como(1, () -> service.criar("bombas"));
        Canal tela = conectar(sala, "t");
        for (long u = 2; u <= 8; u++) como(u, () -> service.entrar(sala.getCodigo()));
        assertThrows(ConflitoException.class, () -> como(9, () -> service.entrar(sala.getCodigo())));
        GameSalaDto assiste = como(9, () -> service.entrar(sala.getCodigo(), true));
        assertEquals(8, assiste.getVaga());
        assertTrue(assiste.isEspectador());
        Canal c9 = conectar(assiste, "c9");
        JsonNode boasVindas = mapper.readTree(c9.recebidas.get(0));
        assertTrue(boasVindas.path("espectador").asBoolean());
        JsonNode lista = ultima(tela);
        assertEquals(8, lista.path("jogadores").size());
        assertEquals(1, lista.path("espectadores").asInt());

        int antes = tela.recebidas.size();
        service.receber(c9, "{\"t\":\"entrada\",\"d\":{\"a\":true}}");
        service.receber(c9, "{\"t\":\"sinal\",\"d\":{}}");
        assertEquals(antes, tela.recebidas.size(), "espectador não controla nem abre canal direto");
        service.receber(tela, "{\"t\":\"todos\",\"d\":{\"fase\":\"jogando\"}}");
        assertEquals("host", ultima(c9).path("t").asString(), "espectador vê o que é público");
    }

    @Test
    void espectadorEntraNaRodadaSeguinte() throws Exception {
        GameSalaDto sala = como(1, () -> service.criar("bombas"));
        Canal tela = conectar(sala, "t");
        Canal p2 = conectar(como(2, () -> service.entrar(sala.getCodigo())), "p2");
        service.receber(tela, "{\"t\":\"fase\",\"emPartida\":true}");
        GameSalaDto assiste = como(3, () -> service.entrar(sala.getCodigo(), true));
        assertTrue(assiste.isEspectador(), "com partida em andamento espera mesmo com vaga livre");
        Canal c3 = conectar(assiste, "c3");
        service.receber(tela, "{\"t\":\"fase\",\"emPartida\":false}");
        JsonNode aviso = ultima(c3).path("t").asString().equals("vaga") ? ultima(c3)
                : mapper.readTree(c3.recebidas.stream().filter(m -> m.contains("\"t\":\"vaga\"")).findFirst().orElseThrow());
        assertEquals(2, aviso.path("vaga").asInt());
        assertFalse(aviso.path("espectador").asBoolean());
        service.receber(c3, "{\"t\":\"entrada\",\"d\":{\"a\":true}}");
        JsonNode entrada = ultima(tela);
        assertEquals("entrada", entrada.path("t").asString());
        assertEquals(2, entrada.path("vaga").asInt());
        assertEquals(2, como(3, () -> service.entrar(sala.getCodigo())).getVaga(), "volta para a vaga nova");
        assertNull(p2.fechadoPor);
    }

    @Test
    void espectadorQueCaiNaoGuardaLugar() throws Exception {
        GameSalaDto sala = como(1, () -> service.criar("bombas"));
        Canal tela = conectar(sala, "t");
        service.receber(tela, "{\"t\":\"fase\",\"emPartida\":true}");
        Canal c2 = conectar(como(2, () -> service.entrar(sala.getCodigo(), true)), "c2");
        service.desconectar(c2);
        assertTrue(ultima(tela).has("espectadores"), "a contagem vai mesmo quando zera");
        assertEquals(0, ultima(tela).path("espectadores").asInt());
        GameSalaDto volta = como(2, () -> service.entrar(sala.getCodigo(), true));
        assertEquals(8, volta.getVaga());
    }

    @Test
    void listaDeSalasNativasSeparaJogadoresDeEspectadores() {
        GameSalaDto sala = como(1, () -> service.criar("bombas"));
        conectar(sala, "t");
        for (long u = 2; u <= 8; u++) {
            long id = u;
            conectar(como(id, () -> service.entrar(sala.getCodigo())), "p" + id);
        }
        conectar(como(9, () -> service.entrar(sala.getCodigo(), true)), "c9");
        var resumo = como(2, service::salasNativas).get(0);
        assertEquals(8, resumo.getJogadores());
        assertEquals(1, resumo.getEspectadores());
        assertEquals(8, resumo.getNomesJogadores().size());
        assertTrue(resumo.getNomesJogadores().stream().noneMatch(n -> n.contains("9")), "o espectador não aparece como jogador");
    }

    @Test
    void promocaoSegueAOrdemDeChegadaENaoONumeroDaVaga() throws Exception {
        GameSalaDto sala = como(1, () -> service.criar("bombas"));
        Canal tela = conectar(sala, "t");
        Canal p2 = conectar(como(2, () -> service.entrar(sala.getCodigo())), "p2");
        for (long u = 3; u <= 8; u++) {
            long id = u;
            conectar(como(id, () -> service.entrar(sala.getCodigo())), "p" + id);
        }
        service.receber(tela, "{\"t\":\"fase\",\"emPartida\":true}");
        Canal a = conectar(como(9, () -> service.entrar(sala.getCodigo(), true)), "a");
        Canal b = conectar(como(10, () -> service.entrar(sala.getCodigo(), true)), "b");
        service.receber(a, "{\"t\":\"sair\"}");
        GameSalaDto entradaC = como(11, () -> service.entrar(sala.getCodigo(), true));
        assertEquals(8, entradaC.getVaga(), "C reaproveita a vaga que A deixou");
        Canal c = conectar(entradaC, "c");
        service.receber(p2, "{\"t\":\"sair\"}");
        service.receber(tela, "{\"t\":\"fase\",\"emPartida\":false}");
        assertTrue(b.recebidas.stream().anyMatch(m -> m.contains("\"t\":\"vaga\"") && m.contains("\"vaga\":1")),
                "B chegou antes de C e fica com a vaga livre");
        assertTrue(c.recebidas.stream().noneMatch(m -> m.contains("\"t\":\"vaga\"")), "C continua assistindo");
        assertEquals(1, como(10, () -> service.entrar(sala.getCodigo())).getVaga());
        assertTrue(como(11, () -> service.entrar(sala.getCodigo())).isEspectador());
    }

    @Test
    void bilheteAntigoNaoAbreAVagaReaproveitadaPorOutraPessoa() {
        GameSalaDto sala = como(1, () -> service.criar("bombas"));
        Canal tela = conectar(sala, "t");
        service.receber(tela, "{\"t\":\"fase\",\"emPartida\":true}");
        Canal a = conectar(como(2, () -> service.entrar(sala.getCodigo(), true)), "a");
        GameSalaDto segundoBilheteDeA = como(2, () -> service.entrar(sala.getCodigo(), true));
        assertEquals(8, segundoBilheteDeA.getVaga());
        service.receber(a, "{\"t\":\"sair\"}");
        GameSalaDto entradaB = como(3, () -> service.entrar(sala.getCodigo(), true));
        assertEquals(8, entradaB.getVaga());
        Canal intruso = conectar(segundoBilheteDeA, "velho");
        assertEquals("Bilhete inválido ou vencido", intruso.fechadoPor);
        Canal b = conectar(entradaB, "b");
        assertNull(b.fechadoPor, "o bilhete novo continua valendo para quem entrou");
    }

    @Test
    void pessoaSemAvatarEntraComoJogador() throws Exception {
        GameSalaDto sala = como(99, () -> service.criar("bombas"));
        Canal tela = conectar(sala, "t");
        JsonNode boasVindas = mapper.readTree(tela.recebidas.get(0));
        assertEquals("sala", boasVindas.path("t").asString());
        assertEquals(sala.getCodigo(), boasVindas.path("codigo").asString());
        assertTrue(boasVindas.path("anfitriao").asBoolean());
        assertEquals("Jogador", boasVindas.path("jogadores").get(0).path("nome").asString());
        assertTrue(boasVindas.path("jogadores").get(0).path("avatar").isNull());
    }

    @Test
    void bilheteEUsoUnicoEVence() {
        GameSalaDto sala = como(1, () -> service.criar("bombas"));
        Canal primeira = conectar(sala, "a");
        assertNull(primeira.fechadoPor);
        Canal repetida = conectar(sala, "b");
        assertEquals("Bilhete inválido ou vencido", repetida.fechadoPor);
        Canal semBilhete = new Canal("c");
        service.conectar(null, semBilhete);
        assertEquals("Bilhete inválido ou vencido", semBilhete.fechadoPor);
        GameSalaDto p2 = como(2, () -> service.entrar(sala.getCodigo()));
        relogio.andar(Duration.ofSeconds(61));
        Canal tarde = conectar(p2, "d");
        assertEquals("Bilhete inválido ou vencido", tarde.fechadoPor);
    }

    @Test
    void repassaEntradaDoCelularParaATelaEAvisosDaTelaParaOsCelulares() throws Exception {
        GameSalaDto sala = como(1, () -> service.criar("bombas"));
        Canal tela = conectar(sala, "t");
        Canal p2 = conectar(como(2, () -> service.entrar(sala.getCodigo())), "p2");
        Canal p3 = conectar(como(3, () -> service.entrar(sala.getCodigo())), "p3");
        assertTrue(ultima(tela).path("jogadores").get(2).path("conectado").asBoolean());

        service.receber(p2, "{\"t\":\"entrada\",\"d\":{\"direcao\":\"cima\",\"a\":true}}");
        JsonNode entrada = ultima(tela);
        assertEquals("entrada", entrada.path("t").asString());
        assertEquals(1, entrada.path("vaga").asInt());
        assertEquals("cima", entrada.path("d").path("direcao").asString());

        service.receber(tela, "{\"t\":\"todos\",\"d\":{\"fase\":\"jogando\"}}");
        assertEquals("jogando", ultima(p2).path("d").path("fase").asString());
        assertEquals("host", ultima(p3).path("t").asString());

        int antes = p2.recebidas.size();
        service.receber(tela, "{\"t\":\"para\",\"vaga\":2,\"d\":{\"vibrar\":80}}");
        assertEquals(80, ultima(p3).path("d").path("vibrar").asInt());
        assertEquals(antes, p2.recebidas.size());
        service.receber(tela, "{\"t\":\"para\",\"vaga\":0,\"d\":{}}");
        service.receber(tela, "{\"t\":\"para\",\"vaga\":7,\"d\":{}}");

        service.receber(p2, "{\"t\":\"ping\"}");
        assertEquals("pong", ultima(p2).path("t").asString());
    }

    @Test
    void celularNaoFalaComoTelaEMensagensRuinsVoltamErro() throws Exception {
        GameSalaDto sala = como(1, () -> service.criar("bombas"));
        Canal tela = conectar(sala, "t");
        Canal p2 = conectar(como(2, () -> service.entrar(sala.getCodigo())), "p2");
        service.receber(p2, "{\"t\":\"todos\",\"d\":{}}");
        assertEquals("erro", ultima(p2).path("t").asString());
        service.receber(tela, "{\"t\":\"qualquer\"}");
        assertEquals("erro", ultima(tela).path("t").asString());
        service.receber(p2, "{x");
        assertEquals("Mensagem inválida", ultima(p2).path("m").asString());
        service.receber(p2, "[1]");
        assertEquals("Mensagem inválida", ultima(p2).path("m").asString());
        char[] grande = new char[GameSalaServiceImpl.MAX_MENSAGEM + 1];
        java.util.Arrays.fill(grande, 'a');
        service.receber(p2, new String(grande));
        assertEquals("Mensagem grande demais", ultima(p2).path("m").asString());
        int antes = tela.recebidas.size();
        service.receber(new Canal("desconhecido"), "{\"t\":\"entrada\"}");
        service.receber(p2, null);
        assertEquals(antes, tela.recebidas.size());
    }

    @Test
    void limitaMensagensPorSegundo() {
        GameSalaDto sala = como(1, () -> service.criar("bombas"));
        Canal tela = conectar(sala, "t");
        Canal p2 = conectar(como(2, () -> service.entrar(sala.getCodigo())), "p2");
        int antes = tela.recebidas.size();
        for (int i = 0; i < GameSalaServiceImpl.MAX_POR_SEGUNDO + 20; i++) service.receber(p2, "{\"t\":\"entrada\",\"d\":{}}");
        assertEquals(antes + GameSalaServiceImpl.MAX_POR_SEGUNDO, tela.recebidas.size());
        relogio.andar(Duration.ofSeconds(1));
        service.receber(p2, "{\"t\":\"entrada\",\"d\":{}}");
        assertEquals(antes + GameSalaServiceImpl.MAX_POR_SEGUNDO + 1, tela.recebidas.size());
    }

    @Test
    void telaPodeMandarMensagensMaioresEMaisFrequentesQueOCelular() throws Exception {
        GameSalaDto sala = como(1, () -> service.criar("bombas"));
        Canal tela = conectar(sala, "t");
        Canal p2 = conectar(como(2, () -> service.entrar(sala.getCodigo())), "p2");
        String recheio = "a".repeat(GameSalaServiceImpl.MAX_MENSAGEM + 100);
        int antes = p2.recebidas.size();
        service.receber(tela, "{\"t\":\"todos\",\"d\":{\"q\":\"" + recheio + "\"}}");
        assertEquals(antes + 1, p2.recebidas.size());
        assertEquals(recheio, ultima(p2).path("d").path("q").asString());
        char[] grande = new char[GameSalaServiceImpl.MAX_MENSAGEM_TELA + 1];
        java.util.Arrays.fill(grande, 'a');
        service.receber(tela, new String(grande));
        assertEquals("Mensagem grande demais", ultima(tela).path("m").asString());
        relogio.andar(Duration.ofSeconds(1));
        antes = p2.recebidas.size();
        for (int i = 0; i < GameSalaServiceImpl.MAX_POR_SEGUNDO_TELA + 10; i++) service.receber(tela, "{\"t\":\"para\",\"vaga\":1,\"d\":{}}");
        assertEquals(antes + GameSalaServiceImpl.MAX_POR_SEGUNDO_TELA, p2.recebidas.size());
    }

    @Test
    void sinalDaConexaoDiretaVaiDoCelularSoParaATela() throws Exception {
        GameSalaDto sala = como(1, () -> service.criar("bombas"));
        Canal tela = conectar(sala, "t");
        Canal p2 = conectar(como(2, () -> service.entrar(sala.getCodigo())), "p2");
        Canal p3 = conectar(como(3, () -> service.entrar(sala.getCodigo())), "p3");
        int antes = p3.recebidas.size();
        service.receber(p2, "{\"t\":\"sinal\",\"d\":{\"tipo\":\"resposta\",\"sdp\":\"v=0\"}}");
        JsonNode u = ultima(tela);
        assertEquals("sinal", u.path("t").asString());
        assertEquals(1, u.path("vaga").asInt());
        assertEquals("resposta", u.path("d").path("tipo").asString());
        assertEquals(antes, p3.recebidas.size());
    }

    @Test
    void entradaSemTelaConectadaSePerdeSemErro() {
        GameSalaDto sala = como(1, () -> service.criar("bombas"));
        Canal p2 = conectar(como(2, () -> service.entrar(sala.getCodigo())), "p2");
        int antes = p2.recebidas.size();
        service.receber(p2, "{\"t\":\"entrada\",\"d\":{}}");
        assertEquals(antes, p2.recebidas.size());
    }

    @Test
    void quemCaiGuardaAVagaEOutroAparelhoDerrubaOAnterior() throws Exception {
        GameSalaDto sala = como(1, () -> service.criar("bombas"));
        Canal tela = conectar(sala, "t");
        Canal p2 = conectar(como(2, () -> service.entrar(sala.getCodigo())), "p2");
        service.desconectar(p2);
        assertFalse(ultima(tela).path("jogadores").get(1).path("conectado").asBoolean());
        service.desconectar(p2);
        Canal p2b = conectar(como(2, () -> service.entrar(sala.getCodigo())), "p2b");
        assertTrue(ultima(tela).path("jogadores").get(1).path("conectado").asBoolean());
        Canal p2c = conectar(como(2, () -> service.entrar(sala.getCodigo())), "p2c");
        assertEquals("Conectado em outro aparelho", p2b.fechadoPor);
        service.desconectar(p2b);
        assertTrue(ultima(tela).path("jogadores").get(1).path("conectado").asBoolean());
        assertNull(p2c.fechadoPor);
    }

    @Test
    void celularSaiELiberaAVaga() throws Exception {
        GameSalaDto sala = como(1, () -> service.criar("bombas"));
        Canal tela = conectar(sala, "t");
        Canal p2 = conectar(como(2, () -> service.entrar(sala.getCodigo())), "p2");
        service.receber(p2, "{\"t\":\"sair\"}");
        assertEquals("Saiu da sala", p2.fechadoPor);
        assertEquals(1, ultima(tela).path("jogadores").size());
        assertEquals(1, como(3, () -> service.entrar(sala.getCodigo())).getVaga());
    }

    @Test
    void telaFechaASala() throws Exception {
        GameSalaDto sala = como(1, () -> service.criar("bombas"));
        Canal tela = conectar(sala, "t");
        Canal p2 = conectar(como(2, () -> service.entrar(sala.getCodigo())), "p2");
        como(3, () -> service.entrar(sala.getCodigo()));
        service.receber(tela, "{\"t\":\"fechar\"}");
        assertEquals("fechada", ultima(p2).path("t").asString());
        assertEquals("Quem hospeda fechou a sala", p2.fechadoPor);
        assertEquals(0, service.salasAbertas());
        assertTrue(service.bilhetesGuardados().isEmpty());
    }

    @Test
    void limpezaFechaSalaVaziaOciosaEAntigaEApagaBilhetesVencidos() {
        GameSalaDto vazia = como(1, () -> service.criar("bombas"));
        GameSalaDto ativa = como(2, () -> service.criar("bombas"));
        Canal tela = conectar(ativa, "t");
        assertEquals(1, service.bilhetesGuardados().size());
        relogio.andar(Duration.ofMinutes(4));
        service.limpar();
        assertEquals(2, service.salasAbertas());
        assertTrue(service.bilhetesGuardados().isEmpty());
        relogio.andar(Duration.ofMinutes(1));
        service.limpar();
        assertEquals(1, service.salasAbertas());
        assertThrows(NaoEncontradoException.class, () -> como(3, () -> service.entrar(vazia.getCodigo())));
        relogio.andar(Duration.ofHours(6));
        service.limpar();
        assertEquals(0, service.salasAbertas());
        assertEquals("Sala encerrada por tempo", tela.fechadoPor);
    }

    @Test
    void recusaQuandoHaSalasDemais() {
        for (long u = 1; u <= GameSalaServiceImpl.MAX_SALAS; u++) como(u + 1000, () -> service.criar("bombas"));
        assertThrows(ConflitoException.class, () -> como(1, () -> service.criar("bombas")));
    }

    @Test
    void snesSoAbreQuandoHabilitadoEComCartuchoPublicado() {
        assertThrows(EntradaInvalidaException.class, () -> como(1, () -> service.criar("sn-" + CARTUCHO)));
        service = new GameSalaServiceImpl(autorizacao, avatares, mapper, relogio, new SecureRandom(), biblioteca, true, banimentos);
        assertThrows(EntradaInvalidaException.class, () -> como(1, () -> service.criar("sn-123")));
        assertThrows(NaoEncontradoException.class, () -> como(1, () -> service.criar("sn-" + CARTUCHO)));
    }

    @Test
    void semLiberacaoDeEmulacaoSalaSnesRecusadaPorCriacaoCodigoListaESaveMasSalaNativaSegue() {
        service = new GameSalaServiceImpl(autorizacao, avatares, mapper, relogio, new SecureRandom(), biblioteca, true, banimentos);
        when(biblioteca.hashDoCartucho(CARTUCHO)).thenReturn(Optional.of(ROM));
        GameSalaDto snes = como(1, () -> service.criar("sn-" + CARTUCHO));
        conectar(snes, "host");
        when(autorizacao.exigir(Modulo.GAMES_EMULACAO, Acao.LEITURA)).thenThrow(new AcessoNegadoException("Emulação não liberada."));
        String pc = "c".repeat(32);
        assertThrows(AcessoNegadoException.class, () -> como(2, () -> service.criar("sn-" + CARTUCHO)));
        assertThrows(AcessoNegadoException.class, () -> como(2, () -> service.criarSnesDeEstado("sn-" + CARTUCHO, pc, ROM, MOTOR, new byte[]{1})));
        assertThrows(AcessoNegadoException.class, () -> como(2, () -> service.entrarSnes(snes.getCodigo())));
        assertThrows(AcessoNegadoException.class, () -> como(2, () -> service.salasSnes()));
        assertThrows(AcessoNegadoException.class, () -> como(2, () -> service.quadrosSnes(snes.getCodigo(), 0, pc)));
        assertThrows(AcessoNegadoException.class, () -> como(2, () -> service.estadoInicialSnes(snes.getCodigo(), pc)));
        assertThrows(AcessoNegadoException.class, () -> {
            usuarioAtual = 1;
            service.fecharSnes(snes.getCodigo(), null);
        });
        GameSalaDto nativa = como(3, () -> service.criar("bombas"));
        assertEquals("bombas", nativa.getJogo());
    }

    @Test
    void banimentoVigenteRecusaAbrirEEntrarPorCodigoMasNaoTiraQuemNaoFoiBanido() {
        service = new GameSalaServiceImpl(autorizacao, avatares, mapper, relogio, new SecureRandom(), biblioteca, true, banimentos);
        when(biblioteca.hashDoCartucho(CARTUCHO)).thenReturn(Optional.of(ROM));
        GameSalaDto nativa = como(1, () -> service.criar("bombas"));
        conectar(nativa, "host");
        GameSalaDto snes = como(4, () -> service.criar("sn-" + CARTUCHO));
        conectar(snes, "host");
        org.mockito.Mockito.doThrow(new AcessoNegadoException("Banido.")).when(banimentos).exigirSemBanimento(2L);
        String pc = "c".repeat(32);
        assertThrows(AcessoNegadoException.class, () -> como(2, () -> service.criar("bombas")));
        assertThrows(AcessoNegadoException.class, () -> como(2, () -> service.criarSnesDeEstado("sn-" + CARTUCHO, pc, ROM, MOTOR, new byte[]{1})));
        assertThrows(AcessoNegadoException.class, () -> como(2, () -> service.entrar(nativa.getCodigo())));
        assertThrows(AcessoNegadoException.class, () -> como(2, () -> service.entrarSnes(snes.getCodigo())));
        assertEquals(nativa.getCodigo(), como(3, () -> service.entrar(nativa.getCodigo())).getCodigo());
    }

    @Test
    void banimentoQueComecaDepoisDoIngressoBarraAAdmissaoSemDerrubarCanalAtivo() {
        service = new GameSalaServiceImpl(autorizacao, avatares, mapper, relogio, new SecureRandom(), biblioteca, true, banimentos);
        when(biblioteca.hashDoCartucho(CARTUCHO)).thenReturn(Optional.of(ROM));
        GameSalaDto nativa = como(1, () -> service.criar("bombas"));
        Canal host = conectar(nativa, "host");
        GameSalaDto ingressoNativo = como(2, () -> service.entrar(nativa.getCodigo()));
        GameSalaDto snes = como(3, () -> service.criar("sn-" + CARTUCHO));
        Canal hostSnes = conectar(snes, "host-snes");
        GameSalaDto ingressoSnes = como(2, () -> service.entrarSnes(snes.getCodigo()));
        GameSalaDto ativo = como(4, () -> service.entrar(nativa.getCodigo()));
        Canal canalAtivo = conectar(ativo, "ativo");
        when(banimentos.bloqueio(2L)).thenReturn(Optional.of("Banido."));
        when(banimentos.bloqueio(4L)).thenReturn(Optional.of("Banido."));
        assertEquals("Banido.", conectar(ingressoNativo, "p2").fechadoPor);
        assertEquals("Banido.", conectar(ingressoSnes, "p2-snes").fechadoPor);
        assertNull(host.fechadoPor);
        assertNull(hostSnes.fechadoPor);
        assertNull(canalAtivo.fechadoPor);
        org.mockito.Mockito.verify(banimentos).registrarParticipacao(org.mockito.ArgumentMatchers.eq("SALA_JOGO"), org.mockito.ArgumentMatchers.eq(nativa.getCodigo()), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(1L));
        org.mockito.Mockito.verify(banimentos).registrarParticipacao(org.mockito.ArgumentMatchers.eq("SALA_JOGO"), org.mockito.ArgumentMatchers.eq(nativa.getCodigo()), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(4L));
        org.mockito.Mockito.verify(banimentos, org.mockito.Mockito.never()).registrarParticipacao(org.mockito.ArgumentMatchers.eq("SALA_JOGO"), org.mockito.ArgumentMatchers.eq(nativa.getCodigo()), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(2L));
    }

    @Test
    void verificadorRecusaQuemTemBanimentoVigenteComODiaDoFim() {
        java.time.LocalDateTime agora = java.time.LocalDateTime.of(2026, 12, 19, 10, 0);
        java.time.Clock fixo = java.time.Clock.fixed(agora.toInstant(java.time.ZoneOffset.UTC), java.time.ZoneOffset.UTC);
        br.com.nord_tool_backend.repository.GamesModeracaoRepository moderacao = mock(br.com.nord_tool_backend.repository.GamesModeracaoRepository.class);
        GamesBanimentoVerificador verificador = new GamesBanimentoVerificador(moderacao, fixo, new GamesParticipacoes(fixo));
        when(moderacao.banimentoVigente(2L, agora)).thenReturn(Optional.of(new br.com.nord_tool_backend.dto.GamesBanimentoDto(
                4L, 2L, agora, java.time.LocalDateTime.of(2026, 12, 26, 10, 0), "ASSEDIO")));
        AcessoNegadoException e = assertThrows(AcessoNegadoException.class, () -> verificador.exigirSemBanimento(2L));
        assertTrue(e.getMessage().contains("26/12 às 10:00"), e.getMessage());
        when(moderacao.banimentoVigente(3L, agora)).thenReturn(Optional.empty());
        verificador.exigirSemBanimento(3L);
    }

    private static final String COMECAR_SNES = "{\"t\":\"snes-comecar\"}";

    private Canal[] partidaSnes() {
        service = new GameSalaServiceImpl(autorizacao, avatares, mapper, relogio, new SecureRandom(), biblioteca, true, banimentos);
        when(biblioteca.hashDoCartucho(CARTUCHO)).thenReturn(Optional.of(ROM));
        GameSalaDto anfitriao = como(1, () -> service.criar("sn-" + CARTUCHO));
        Canal a = conectar(anfitriao, "host");
        assertThrows(NaoEncontradoException.class, () -> como(2, () -> service.entrar(anfitriao.getCodigo())));
        Canal b = conectar(como(2, () -> service.entrarSnes(anfitriao.getCodigo())), "guest");
        return new Canal[]{a, b};
    }

    private String pronto(String motor, boolean pal) {
        return mapper.createObjectNode().put("t", "snes-pronto").put("sha256", ROM).put("motor", motor).put("pal", pal).toString();
    }

    private static byte[] amostraEstadoInicial() {
        byte[] dados = new byte[264976];
        ByteBuffer.wrap(dados).order(ByteOrder.LITTLE_ENDIAN)
                .put((byte) 'L').put((byte) 'S').put((byte) 'S').put((byte) 'F').putInt(2).putInt(dados.length);
        dados[128] = 12;
        return dados;
    }

    @Test
    void snesRestauraMutuamenteMesmoSaveEEntradaTardiaRecebeMesmaOrigem() throws Exception {
        service = new GameSalaServiceImpl(autorizacao, avatares, mapper, relogio, new SecureRandom(), biblioteca, true, banimentos);
        when(biblioteca.hashDoCartucho(CARTUCHO)).thenReturn(Optional.of(ROM));
        byte[] salva = amostraEstadoInicial();
        String pc = "1".repeat(32), controle = "2".repeat(32), tardio = "3".repeat(32);
        GameSalaDto ingresso = como(1, () -> service.criarSnesDeEstado("sn-" + CARTUCHO, pc, ROM, MOTOR, salva));
        String codigo = ingresso.getCodigo();
        assertThrows(AcessoNegadoException.class, () -> como(1, () -> service.estadoInicialSnes(codigo, pc)));
        Canal host = conectar(ingresso, "host-save");
        JsonNode seed = como(1, () -> service.estadoInicialSnes(codigo, pc));
        String digest = seed.path("shaEstado").asString();
        assertEquals(64, digest.length());
        assertEquals(ROM, seed.path("sha256").asString());
        assertEquals(MOTOR, seed.path("motor").asString());
        assertArrayEquals(salva, Base64.getDecoder().decode(seed.path("estado").asString()));
        assertThrows(AcessoNegadoException.class, () -> como(1, () -> service.estadoInicialSnes(codigo, controle)));
        assertThrows(AcessoNegadoException.class, () -> como(2, () -> service.estadoInicialSnes(codigo, pc)));
        assertTrue(host.recebidas.stream().anyMatch(v -> v.contains(digest) && v.contains("\"t\":\"sala\"")));
        assertThrows(EntradaInvalidaException.class, () -> como(2, () -> service.entrarSnes(codigo)));
        Canal convidado = conectar(como(2, () -> service.entrarSnes(codigo, controle)), "guest-save");
        assertEquals(seed, como(2, () -> service.estadoInicialSnes(codigo, controle)));
        service.receber(host, pronto(MOTOR, false));
        assertTrue(ultima(host).path("m").asString().contains("inválidos"));
        String ack = ((tools.jackson.databind.node.ObjectNode) mapper.readTree(pronto(MOTOR, false)))
                .put("shaEstado", digest).toString();
        service.receber(host, ack);
        service.receber(convidado, pronto(MOTOR, false));
        service.receber(host, COMECAR_SNES);
        assertFalse(ultima(host).path("podeComecar").asBoolean());
        service.receber(convidado, ack);
        service.receber(host, COMECAR_SNES);
        assertEquals(digest, ultima(host).path("shaEstado").asString());
        assertEquals(digest, ultima(convidado).path("shaEstado").asString());
        service.receber(host, "{\"t\":\"snes-quadros\",\"d\":[[0,1,5,0,0,0]]}");
        Canal atrasado = conectar(como(3, () -> service.entrarSnes(codigo, tardio)), "tardio-save");
        assertTrue(atrasado.recebidas.stream().anyMatch(v -> v.contains(digest) && v.contains("\"replay\":true")));
        assertEquals(seed, como(3, () -> service.estadoInicialSnes(codigo, tardio)));
        assertEquals("[[0,1,5,0,0,0]]", como(3, () -> service.quadrosSnes(codigo, 0, tardio)).path("quadros").toString());
        assertThrows(ConflitoException.class, () -> como(1, () -> service.criarSnesDeEstado("sn-" + CARTUCHO, pc, ROM, MOTOR, salva)));
    }

    @Test
    void snesRejeitaFormatoTamanhoCartuchoOuDispositivoErradoSemCriarSala() {
        service = new GameSalaServiceImpl(autorizacao, avatares, mapper, relogio, new SecureRandom(), biblioteca, true, banimentos);
        when(biblioteca.hashDoCartucho(CARTUCHO)).thenReturn(Optional.of(ROM));
        String jogo = "sn-" + CARTUCHO, pc = "1".repeat(32);
        byte[] valido = amostraEstadoInicial(), invalido = valido.clone();
        invalido[8]++;
        assertThrows(EntradaInvalidaException.class, () -> como(1, () -> service.criarSnesDeEstado(jogo, pc, ROM, MOTOR, invalido)));
        assertThrows(EntradaInvalidaException.class, () -> como(1, () -> service.criarSnesDeEstado(jogo, pc, "b".repeat(64), MOTOR, valido)));
        assertThrows(EntradaInvalidaException.class, () -> como(1, () -> service.criarSnesDeEstado(jogo, null, ROM, MOTOR, valido)));
        assertThrows(EntradaInvalidaException.class, () -> como(1, () -> service.criarSnesDeEstado(jogo, pc, ROM, MOTOR, new byte[1048577])));
        assertEquals(0, service.salasAbertas());
    }

    @Test
    void snesMesmaContaEmDoisAparelhosTemVagasControlesEPermissoesSeparados() throws Exception {
        service = new GameSalaServiceImpl(autorizacao, avatares, mapper, relogio, new SecureRandom(), biblioteca, true, banimentos);
        when(biblioteca.hashDoCartucho(CARTUCHO)).thenReturn(Optional.of(ROM));
        String pc = "1".repeat(32), celular = "2".repeat(32), outro = "3".repeat(32);
        GameSalaDto ingressoPc = como(1, () -> service.criar("sn-" + CARTUCHO, pc));
        String codigo = ingressoPc.getCodigo();
        Canal host = conectar(ingressoPc, "pc-mesma-conta");
        service.receber(host, pronto(MOTOR, false));
        service.receber(host, COMECAR_SNES);
        service.receber(host, "{\"t\":\"snes-quadros\",\"d\":[[0,1,0,0,0,0]]}");

        assertThrows(ConflitoException.class, () -> como(1, () -> service.criar("sn-" + CARTUCHO, celular)));
        assertThrows(AcessoNegadoException.class, () -> como(1, () -> service.quadrosSnes(codigo, 0, celular)));
        assertThrows(AcessoNegadoException.class, () -> como(1, () -> { service.fecharSnes(codigo); return null; }));
        assertThrows(EntradaInvalidaException.class, () -> como(1, () -> service.entrarSnes(codigo, "invalido")));
        GameSalaDto ingressoCel = como(1, () -> service.entrarSnes(codigo, celular));
        assertTrue(ingressoPc.isAnfitriao());
        assertFalse(ingressoCel.isAnfitriao());
        assertEquals(1, ingressoCel.getVaga());
        Canal convidado = conectar(ingressoCel, "cel-mesma-conta");
        assertNull(host.fechadoPor);
        assertTrue(convidado.recebidas.stream().anyMatch(msg -> msg.contains("\"replay\":true")));
        assertEquals("[[0,1,0,0,0,0]]", como(1, () -> service.quadrosSnes(codigo, 0, celular)).path("quadros").toString());
        assertThrows(AcessoNegadoException.class, () -> como(1, () -> service.quadrosSnes(codigo, 0, outro)));
        assertThrows(AcessoNegadoException.class, () -> como(1, () -> { service.fecharSnes(codigo, celular); return null; }));
        assertThrows(AcessoNegadoException.class, () -> como(2, () -> service.quadrosSnes(codigo, 0, celular)));

        service.receber(convidado, pronto(MOTOR, false));
        service.receber(convidado, "{\"t\":\"snes-presente\"}");
        service.receber(convidado, "{\"t\":\"snes-entrada\",\"n\":0,\"mask\":8}");
        assertEquals(1, ultima(host).path("vaga").asInt());
        assertEquals(8, ultima(host).path("mask").asInt());

        GameSalaDto retorno = como(1, () -> service.entrarSnes(codigo, celular));
        assertEquals(ingressoCel.getVaga(), retorno.getVaga());
        Canal novo = conectar(retorno, "cel-retorno");
        assertEquals("Conectado em outro aparelho", convidado.fechadoPor);
        assertNull(host.fechadoPor);
        service.receber(novo, "{\"t\":\"sair\"}");
        assertNull(host.fechadoPor);
        assertEquals(1, service.salasAbertas());
        assertFalse(host.recebidas.stream().anyMatch(msg -> msg.contains("snes-pausa")));
        assertEquals(1, como(1, service::salasSnes).get(0).getJogadores());
    }

    @Test
    void snesConvidadoPreparandoNaoFechaSalaQuandoAnfitriaoTentaIniciar() throws Exception {
        Canal[] dupla = partidaSnes();
        Canal host = dupla[0], convidado = dupla[1];
        service.receber(host, pronto(MOTOR, false));
        service.receber(host, COMECAR_SNES);
        assertEquals("snes-lobby", ultima(host).path("t").asString());
        assertFalse(ultima(host).path("podeComecar").asBoolean());

        service.receber(convidado, pronto(MOTOR, false));
        assertTrue(ultima(host).path("podeComecar").asBoolean());
        service.receber(host, COMECAR_SNES);
        assertEquals("snes-iniciar", ultima(host).path("t").asString());
        assertEquals("snes-iniciar", ultima(convidado).path("t").asString());
    }

    @Test
    void pulsoSnesAplicaControleNoServidorEEntregaMesmoQuadroParaTodos() throws Exception {
        Canal[] dupla = partidaSnes();
        Canal host = dupla[0], convidado = dupla[1];
        assertTrue(mapper.readTree(host.recebidas.get(0)).path("snesEco").asBoolean());
        service.receber(host, pronto(MOTOR, false));
        service.receber(convidado, pronto(MOTOR, false));
        service.receber(host, COMECAR_SNES);
        service.receber(convidado, "{\"t\":\"snes-pulso\",\"n\":0,\"q\":1,\"mask\":4095}");
        assertEquals("snes-iniciar", ultima(host).path("t").asString());
        service.receber(host, "{\"t\":\"snes-pulso\",\"n\":0,\"q\":1,\"mask\":0}");
        int antes = host.recebidas.size();
        service.receber(convidado, "{\"t\":\"snes-entrada\",\"n\":0,\"mask\":8,\"vaga\":0}");
        assertEquals(antes, host.recebidas.size(), "O comando nao precisa ir ao anfitriao e voltar");
        service.receber(host, "{\"t\":\"snes-pulso\",\"n\":1,\"q\":2,\"mask\":7}");
        assertEquals("[[1,7,8,0,0,0],[2,7,8,0,0,0]]", ultima(host).path("d").toString());
        assertEquals(ultima(host), ultima(convidado));
        service.desconectar(convidado);
        service.receber(host, "{\"t\":\"snes-pulso\",\"n\":3,\"q\":1,\"mask\":7}");
        assertEquals("[[3,7,0,0,0,0]]", ultima(host).path("d").toString());
    }

    @Test
    void aberturaDiretaNaoEsperaConvidadoAindaCarregando() throws Exception {
        Canal[] dupla = partidaSnes();
        Canal host = dupla[0], convidado = dupla[1];
        String direto = "{\"t\":\"snes-comecar\",\"direto\":true}";
        assertTrue(mapper.readTree(host.recebidas.get(0)).path("snesInicioDireto").asBoolean());
        service.receber(convidado, direto);
        service.receber(host, pronto(MOTOR, false));
        service.receber(host, direto);
        assertEquals("snes-iniciar", ultima(host).path("t").asString());
        assertFalse(ultima(host).path("replay").asBoolean());
        assertTrue(ultima(convidado).path("replay").asBoolean());
        service.receber(host, "{\"t\":\"snes-pulso\",\"n\":0,\"q\":1,\"mask\":0}");
        service.receber(convidado, pronto(MOTOR, false));
        service.receber(convidado, "{\"t\":\"snes-presente\"}");
        service.receber(convidado, "{\"t\":\"snes-entrada\",\"n\":0,\"mask\":8}");
        service.receber(host, "{\"t\":\"snes-pulso\",\"n\":1,\"q\":1,\"mask\":0}");
        assertEquals("[[1,0,8,0,0,0]]", ultima(convidado).path("d").toString());
    }

    @Test
    void aberturaDiretaPreservaBilheteEnquantoConvidadoConecta() throws Exception {
        Canal[] dupla = partidaSnes();
        Canal host = dupla[0];
        String codigo = como(3, service::salasSnes).get(0).getCodigo();
        GameSalaDto reservado = como(3, () -> service.entrarSnes(codigo));
        service.receber(host, pronto(MOTOR, false));
        service.receber(host, "{\"t\":\"snes-comecar\",\"direto\":true}");
        Canal retardatario = conectar(reservado, "reservado-antes-da-abertura");
        assertTrue(retardatario.recebidas.stream().anyMatch(msg -> msg.contains("\"replay\":true")));
        assertEquals(2, reservado.getVaga());
    }

    @Test
    void snesDuasVagasEntradaLimitadaQuadrosAutoritativosEDesconexao() throws Exception {
        Canal[] dupla = partidaSnes();
        Canal a = dupla[0], b = dupla[1];
        service.receber(a, pronto(MOTOR, false));
        service.receber(b, pronto(MOTOR, false));
        assertTrue(ultima(a).path("podeComecar").asBoolean());
        service.receber(a, COMECAR_SNES);
        assertEquals("snes-iniciar", ultima(a).path("t").asString());
        assertEquals("snes-iniciar", ultima(b).path("t").asString());
        service.receber(b, "{\"t\":\"snes-entrada\",\"n\":0,\"mask\":8}");
        assertEquals(8, ultima(a).path("mask").asInt());
        service.receber(b, "{\"t\":\"snes-entrada\",\"n\":0,\"mask\":1}");
        assertEquals(8, ultima(a).path("mask").asInt());
        service.receber(b, "{\"t\":\"snes-entrada\",\"n\":1,\"mask\":4096}");
        assertEquals(8, ultima(a).path("mask").asInt());
        service.receber(b, "{\"t\":\"snes-quadros\",\"d\":[[0,0,8]]}");
        assertEquals("snes-iniciar", ultima(b).path("t").asString());
        service.receber(a, "{\"t\":\"snes-quadros\",\"d\":[[0,0,8],[1,1,8]]}");
        assertEquals("snes-quadros", ultima(b).path("t").asString());
        assertEquals(2, ultima(b).path("d").size());
        service.desconectar(b);
        assertTrue(a.recebidas.stream().anyMatch(msg -> msg.contains("snes-soltar")));
        assertFalse(a.recebidas.stream().anyMatch(msg -> msg.contains("snes-pausa")));
        assertEquals(1, service.salasAbertas());
    }

    @Test
    void snesNaoComecaComRegiaoDivergenteNemAceitaSaltoDeQuadro() throws Exception {
        Canal[] dupla = partidaSnes();
        service.receber(dupla[0], pronto(MOTOR, true));
        service.receber(dupla[1], pronto(MOTOR, false));
        service.receber(dupla[0], COMECAR_SNES);
        assertEquals("erro", ultima(dupla[0]).path("t").asString());
        Canal[] nova = partidaSnes();
        service.receber(nova[0], pronto(MOTOR, false));
        service.receber(nova[1], pronto(MOTOR, false));
        service.receber(nova[0], COMECAR_SNES);
        service.receber(nova[0], "{\"t\":\"snes-quadros\",\"d\":[[1,0,8]]}");
        assertEquals("snes-pausa", ultima(nova[1]).path("t").asString());
    }

    @Test
    void salaSnesDescobertaSemCodigoEEncerramentoSomenteAnfitriao() throws Exception {
        Canal[] dupla = partidaSnes();
        como(4, () -> service.criar("bombas"));
        var lista = como(2, service::salasSnes);
        assertEquals(1, lista.size());
        var sala = lista.get(0);
        assertEquals("sn-" + CARTUCHO, sala.getJogo());
        assertTrue(sala.isAnfitriaoConectado());
        assertEquals(2, sala.getJogadores());
        assertThrows(AcessoNegadoException.class, () -> como(2, () -> {
            service.fecharSnes(sala.getCodigo());
            return null;
        }));
        service.receber(dupla[1], "{\"t\":\"fechar\"}");
        assertEquals("erro", ultima(dupla[1]).path("t").asString());
        como(1, () -> { service.fecharSnes(sala.getCodigo()); return null; });
        assertEquals("fechada", ultima(dupla[1]).path("t").asString());
        assertTrue(como(5, service::salasSnes).isEmpty());
    }

    @Test
    void outroJogadorPodeAssumirSalaQuandoAnfitriaoJaEstaDesconectado() {
        service = new GameSalaServiceImpl(autorizacao, avatares, mapper, relogio, new SecureRandom(), biblioteca, true, banimentos);
        when(biblioteca.hashDoCartucho(CARTUCHO)).thenReturn(Optional.of(ROM));
        GameSalaDto inicio = como(1, () -> service.criar("sn-" + CARTUCHO));
        Canal antigo = conectar(inicio, "host-antigo");
        service.desconectar(antigo);
        GameSalaDto convite = como(2, () -> service.entrarSnes(inicio.getCodigo()));
        Canal novo = conectar(convite, "host-novo");
        assertTrue(novo.recebidas.stream().anyMatch(msg -> msg.contains("snes-host")));
        assertTrue(como(2, service::salasSnes).get(0).isAnfitriaoConectado());
        GameSalaDto retorno = como(2, () -> service.criar("sn-" + CARTUCHO));
        assertTrue(retorno.isAnfitriao());
        assertEquals(inicio.getCodigo(), retorno.getCodigo());
    }

    @Test
    void salaVaziaSoExpiraCincoMinutosAposUltimaSaidaEVisitanteNaoProrroga() {
        Canal[] dupla = partidaSnes();
        var lista = como(2, service::salasSnes);
        String codigo = lista.get(0).getCodigo();
        service.desconectar(dupla[0]);
        assertTrue(como(2, service::salasSnes).get(0).isAnfitriaoConectado());
        relogio.andar(Duration.ofMinutes(12));
        assertEquals(1, como(2, service::salasSnes).size());
        service.desconectar(dupla[1]);
        relogio.andar(Duration.ofMinutes(4));
        como(5, () -> service.entrarSnes(codigo)); // bilhete não consumido
        assertEquals(1, como(1, service::salasSnes).size());
        relogio.andar(Duration.ofMinutes(1));
        assertTrue(como(2, service::salasSnes).isEmpty());
    }

    @Test
    void visitanteConectadoReproduzDesdeOInicioMasNaoPodeEnviarEntradas() throws Exception {
        Canal[] dupla = partidaSnes();
        Canal host = dupla[0], guest = dupla[1];
        String codigo = como(2, service::salasSnes).get(0).getCodigo();
        service.receber(host, pronto(MOTOR, false));
        service.receber(guest, pronto(MOTOR, false));
        service.receber(host, COMECAR_SNES);
        service.receber(host, "{\"t\":\"snes-quadros\",\"d\":[[0,4095,8],[1,1,12]]}");
        assertThrows(AcessoNegadoException.class, () -> como(3, () -> service.quadrosSnes(codigo, 0)));
        assertTrue(como(2, () -> service.quadrosSnes(codigo, 0)).path("disponivel").asBoolean());
        for (int id = 4; id <= 6; id++) {
            int jogador = id;
            conectar(como(jogador, () -> service.entrarSnes(codigo)), "extra" + id);
        }
        GameSalaDto ingresso = como(3, () -> service.entrarSnes(codigo));
        assertTrue(ingresso.isEspectador());
        Canal espectador = conectar(ingresso, "espectador");
        assertTrue(espectador.recebidas.stream().anyMatch(msg -> msg.contains("snes-iniciar") && msg.contains(MOTOR)));
        JsonNode replay = como(3, () -> service.quadrosSnes(codigo, 0));
        assertTrue(replay.path("disponivel").asBoolean());
        assertEquals("[[0,4095,8,0,0,0],[1,1,12,0,0,0]]", replay.path("quadros").toString());
        assertEquals(2, replay.path("ate").asInt());
        assertEquals("[[1,1,12,0,0,0]]", como(3, () -> service.quadrosSnes(codigo, 1)).path("quadros").toString());
        int antes = host.recebidas.size();
        service.receber(espectador, "{\"t\":\"snes-entrada\",\"n\":0,\"mask\":8}");
        service.receber(espectador, pronto(MOTOR, false));
        assertEquals(antes, host.recebidas.size());
        service.receber(host, "{\"t\":\"snes-quadros\",\"d\":[[2,0,8]]}");
        assertEquals("[[2,0,8,0,0,0]]", ultima(espectador).path("d").toString());
        service.desconectar(host);
        var resumo = como(3, service::salasSnes).get(0);
        assertTrue(resumo.isAnfitriaoConectado());
        assertTrue(resumo.isEmPartida());
        assertEquals(codigo, resumo.getCodigo());
        assertTrue(guest.recebidas.stream().anyMatch(msg -> msg.contains("snes-host")));
        assertEquals(0, como(3, () -> service.quadrosSnes(codigo, 0)).path("geracao").asInt());
        service.receber(guest, "{\"t\":\"snes-quadros\",\"d\":[[3,0,8,0,0,0]]}");
        assertEquals("[[3,0,8,0,0,0]]", ultima(espectador).path("d").toString());
        assertEquals(4, como(3, () -> service.quadrosSnes(codigo, 0)).path("ate").asInt());
        assertThrows(AcessoNegadoException.class, () -> como(1, () -> { service.fecharSnes(codigo); return null; }));
    }

    @Test
    void salaNativaContinuaEncontravelDepoisDoInicioEAdmiteSegundoJogador() {
        GameSalaDto host = como(1, () -> service.criar("bombas"));
        assertTrue(como(2, service::salasNativas).isEmpty());
        Canal principal = conectar(host, "native-host");
        assertFalse(como(2, service::salasNativas).get(0).isEmPartida());
        service.receber(principal, "{\"t\":\"fase\",\"emPartida\":true}");
        var resumo = como(2, service::salasNativas).get(0);
        assertTrue(resumo.isEmPartida());
        assertEquals(host.getCodigo(), resumo.getCodigo());
        GameSalaDto segundo = como(2, () -> service.entrar(host.getCodigo()));
        assertEquals(1, segundo.getVaga());
        assertFalse(segundo.isEspectador());
        conectar(segundo, "native-guest");
        assertEquals(2, como(1, service::salasNativas).get(0).getJogadores());
    }

    @Test
    void iniciaComUmaPessoaEAdmiteJogadorDepoisDeSincronizar() throws Exception {
        service = new GameSalaServiceImpl(autorizacao, avatares, mapper, relogio, new SecureRandom(), biblioteca, true, banimentos);
        when(biblioteca.hashDoCartucho(CARTUCHO)).thenReturn(Optional.of(ROM));
        GameSalaDto entradaHost = como(1, () -> service.criar("sn-" + CARTUCHO));
        String codigo = entradaHost.getCodigo();
        Canal host = conectar(entradaHost, "host");
        service.receber(host, pronto(MOTOR, false));
        assertTrue(ultima(host).path("podeComecar").asBoolean());
        service.receber(host, COMECAR_SNES);
        service.receber(host, "{\"t\":\"snes-quadros\",\"d\":[[0,1,0]]}");
        var sala = como(2, service::salasSnes).get(0);
        assertTrue(sala.isEmPartida());
        assertTrue(sala.isPodeSincronizar());
        GameSalaDto ingresso = como(2, () -> service.entrarSnes(codigo));
        assertEquals(1, ingresso.getVaga());
        assertFalse(ingresso.isEspectador());
        Canal visita = conectar(ingresso, "visita");
        assertTrue(visita.recebidas.stream().anyMatch(m -> m.contains("\"replay\":true")));
        assertEquals(1, como(2, () -> service.quadrosSnes(codigo, 0)).path("ate").asInt());
        String botao = "{\"t\":\"snes-entrada\",\"n\":0,\"mask\":8}";
        service.receber(visita, pronto(MOTOR, false));
        int antes = host.recebidas.size();
        service.receber(visita, botao);
        assertEquals(antes, host.recebidas.size());
        service.receber(visita, "{\"t\":\"snes-presente\"}");
        service.receber(visita, botao);
        assertEquals(8, ultima(host).path("mask").asInt());
        service.desconectar(host);
        assertTrue(visita.recebidas.stream().anyMatch(m -> m.contains("snes-host")));
    }

    @Test
    void lobbyDeCincoControlesEntradasIndependentesEReplayCompleto() throws Exception {
        Canal[] dupla = partidaSnes();
        Canal host = dupla[0];
        String codigo = como(2, service::salasSnes).get(0).getCodigo();
        Canal[] convidados = new Canal[4];
        convidados[0] = dupla[1];
        for (int i = 1; i < convidados.length; i++) {
            int id = i + 2;
            GameSalaDto ingresso = como(id, () -> service.entrarSnes(codigo));
            assertEquals(i + 1, ingresso.getVaga());
            assertFalse(ingresso.isEspectador());
            convidados[i] = conectar(ingresso, "guest" + id);
        }
        var resumo = como(7, service::salasSnes).get(0);
        assertEquals(5, resumo.getMaxJogadores());
        assertEquals(5, resumo.getJogadores());
        assertEquals(5, resumo.getNomesJogadores().size());
        service.receber(host, pronto(MOTOR, false));
        for (int i = 0; i < convidados.length; i++) {
            service.receber(convidados[i], pronto(MOTOR, false));
            assertEquals(i == convidados.length - 1, ultima(host).path("podeComecar").asBoolean());
        }
        service.receber(convidados[0], COMECAR_SNES);
        assertFalse(como(7, service::salasSnes).get(0).isEmPartida());
        service.receber(host, COMECAR_SNES);
        assertTrue(como(7, service::salasSnes).get(0).isEmPartida());
        for (int i = 0; i < convidados.length; i++) {
            assertEquals("snes-iniciar", ultima(convidados[i]).path("t").asString());
            // Todos podem emitir seq=0, não compartilham o contador e não podem escolher vaga.
            service.receber(convidados[i], "{\"t\":\"snes-entrada\",\"n\":0,\"mask\":8,\"vaga\":0}");
            assertEquals(i + 1, ultima(host).path("vaga").asInt());
        }
        service.desconectar(convidados[2]);
        assertTrue(como(7, service::salasSnes).get(0).isEmPartida());
        var depois = como(7, service::salasSnes).get(0);
        assertEquals(4, depois.getJogadores());
        GameSalaDto ingresso = como(7, () -> service.entrarSnes(codigo));
        assertFalse(ingresso.isEspectador());
        assertEquals(3, ingresso.getVaga());
        Canal espectador = conectar(ingresso, "viewer");
        service.receber(host, "{\"t\":\"snes-quadros\",\"d\":[[0,7,23,511,0,4095]]}");
        assertEquals("[[0,7,23,511,0,4095]]", ultima(espectador).path("d").toString());
        assertEquals("[[0,7,23,511,0,4095]]", como(7, () -> service.quadrosSnes(codigo, 0)).path("quadros").toString());
    }


    @Test
    void snesServidorEmiteQuadrosSemPulsoEAplicaControlesDeTodos() throws Exception {
        Canal[] dupla = partidaSnes();
        Canal host = dupla[0], convidado = dupla[1];
        String prontoComRelogio = ((tools.jackson.databind.node.ObjectNode) mapper.readTree(pronto(MOTOR, false)))
                .put("relogioServidor", true).toString();
        assertTrue(mapper.readTree(host.recebidas.get(0)).path("snesRelogio").asBoolean());
        service.receber(host, prontoComRelogio);
        service.receber(convidado, prontoComRelogio);
        service.receber(host, COMECAR_SNES);
        assertTrue(ultima(host).path("relogioServidor").asBoolean());
        service.receber(host, "{\"t\":\"snes-pulso\",\"n\":0,\"q\":1,\"mask\":4095}");
        assertEquals("snes-iniciar", ultima(host).path("t").asString());
        service.receber(host, "{\"t\":\"snes-entrada\",\"n\":0,\"mask\":7}");
        service.receber(convidado, "{\"t\":\"snes-entrada\",\"n\":0,\"mask\":8}");
        service.marcarRitmoSnes(1_000_000_000L);
        assertEquals("[[0,7,8,0,0,0]]", ultima(host).path("d").toString());
        assertEquals(ultima(host), ultima(convidado));
        service.marcarRitmoSnes(1_015_000_000L);
        assertEquals(0, ultima(host).path("d").get(0).get(0).asInt());
        service.marcarRitmoSnes(1_017_000_000L);
        assertEquals(1, ultima(host).path("d").get(0).get(0).asInt());
        service.marcarRitmoSnes(2_000_000_000L);
        assertEquals(4, ultima(host).path("d").size());
        assertEquals(5, ultima(host).path("d").get(3).get(0).asInt());
        service.marcarRitmoSnes(2_017_000_000L);
        assertEquals(6, ultima(host).path("d").get(0).get(0).asInt());
        assertEquals(ultima(host), ultima(convidado));
    }

    @Test
    void snesVoltaAoPulsoAoTransferirSalaParaClienteAntigo() throws Exception {
        Canal[] dupla = partidaSnes();
        Canal host = dupla[0], convidado = dupla[1];
        String prontoComRelogio = ((tools.jackson.databind.node.ObjectNode) mapper.readTree(pronto(MOTOR, true)))
                .put("relogioServidor", true).toString();
        service.receber(host, prontoComRelogio);
        service.receber(convidado, pronto(MOTOR, true));
        service.receber(host, COMECAR_SNES);
        service.marcarRitmoSnes(1_000_000_000L);
        service.marcarRitmoSnes(1_017_000_000L);
        assertEquals(0, ultima(convidado).path("d").get(0).get(0).asInt());
        service.marcarRitmoSnes(1_020_000_000L);
        assertEquals(1, ultima(convidado).path("d").get(0).get(0).asInt());
        service.desconectar(host);
        JsonNode troca = null;
        for (String mensagem : convidado.recebidas) {
            JsonNode no = mapper.readTree(mensagem);
            if ("snes-host".equals(no.path("t").asString())) troca = no;
        }
        assertNotNull(troca);
        assertFalse(troca.path("relogioServidor").asBoolean());
        assertEquals(2, troca.path("proximo").asInt());
        service.receber(convidado, "{\"t\":\"snes-pulso\",\"n\":2,\"q\":1,\"mask\":16}");
        assertEquals("[[2,0,16,0,0,0]]", ultima(convidado).path("d").toString());
    }

    /** Monta 100 salas cheias (tela e 7 celulares). Devolve as telas e, por sala, os celulares nas vagas 1 a 7. */
    private List<Canal> salasCheias(int salas, int celulares, List<Canal[]> controles) {
        List<Canal> telas = new ArrayList<>();
        for (int s = 0; s < salas; s++) {
            long dono = 10_000L + s * 10L;
            GameSalaDto sala = como(dono, () -> service.criar("bombas"));
            telas.add(conectar(sala, "tela-" + s));
            Canal[] daSala = new Canal[celulares];
            for (int c = 0; c < celulares; c++) {
                long u = dono + c + 1;
                daSala[c] = conectar(como(u, () -> service.entrar(sala.getCodigo())), "c-" + s + "-" + c);
            }
            controles.add(daSala);
        }
        return telas;
    }

    private static String entradaNumerada(int n) {
        return "{\"t\":\"entrada\",\"d\":{\"n\":" + n + ",\"x\":\"" + (n % 2 == 0 ? "cima" : "baixo") + "\",\"a\":" + (n % 3 == 0) + "}}";
    }

    /**
     * Confere o conteúdo, não só a contagem: cada vaga de 1 a {@code celulares} chega na tela com os números
     * 0 a {@code porVaga - 1}, uma vez cada e em ordem, com o conteúdo que o celular mandou. Assim uma duplicata
     * não esconde uma perda.
     */
    private void conferirEntradas(Canal tela, int antes, int celulares, int porVaga, String rotulo) throws Exception {
        int[] proximo = new int[celulares + 1];
        for (String bruto : tela.recebidas.subList(antes, tela.recebidas.size())) {
            JsonNode m = mapper.readTree(bruto);
            assertEquals("entrada", m.path("t").asString(), rotulo + ": só entradas chegam na tela");
            int vaga = m.path("vaga").asInt();
            assertTrue(vaga >= 1 && vaga <= celulares, rotulo + ": vaga fora da sala");
            int n = m.path("d").path("n").asInt();
            assertEquals(proximo[vaga], n, rotulo + ": vaga " + vaga + " perdeu, repetiu ou trocou a ordem");
            assertEquals(n % 2 == 0 ? "cima" : "baixo", m.path("d").path("x").asString(), rotulo + ": conteúdo mudou");
            assertEquals(n % 3 == 0, m.path("d").path("a").asBoolean(), rotulo + ": conteúdo mudou");
            proximo[vaga]++;
        }
        for (int v = 1; v <= celulares; v++) assertEquals(porVaga, proximo[v], rotulo + ": vaga " + v + " incompleta");
    }

    /**
     * Etapa 308 do NordGames, ensaio em série: 100 salas cheias, 30 entradas por segundo de cada celular durante
     * 10 segundos do relógio do teste. Cada entrada chega uma vez, em ordem e com o mesmo conteúdo, e nenhuma sala cai.
     * O tempo de processamento medido (de parede, numa linha de execução só) vai para o log; não é tempo de CPU,
     * não inclui WebSocket nem rede e não prova o custo do servidor publicado. Ele não é conferido no teste, para
     * não depender da máquina do CI.
     */
    @Test
    void cargaDeCemSalasCheiasSemPerderEntrada() throws Exception {
        int salas = 100, celulares = 7, porSegundo = 30, segundos = 10;
        List<Canal[]> controles = new ArrayList<>();
        List<Canal> telas = salasCheias(salas, celulares, controles);
        assertEquals(salas, service.salasAbertas());
        int[] antes = telas.stream().mapToInt(t -> t.recebidas.size()).toArray();

        long inicio = System.nanoTime();
        int n = 0;
        for (int seg = 0; seg < segundos; seg++) {
            for (int q = 0; q < porSegundo; q++, n++) {
                String entrada = entradaNumerada(n);
                for (Canal[] daSala : controles) for (Canal c : daSala) service.receber(c, entrada);
                relogio.andar(Duration.ofMillis(1000 / porSegundo));
            }
        }
        long ns = System.nanoTime() - inicio;
        long mensagens = (long) salas * celulares * porSegundo * segundos;

        for (int s = 0; s < salas; s++) {
            conferirEntradas(telas.get(s), antes[s], celulares, porSegundo * segundos, "sala " + s);
            assertNull(telas.get(s).fechadoPor);
        }
        assertEquals(salas, service.salasAbertas());
        System.out.printf("carga-salas (em série): %d mensagens em %d ms de tempo de processamento medido"
                        + " (%.1f us por mensagem, %.2f ms por sala por segundo simulado)%n",
                mensagens, ns / 1_000_000, ns / 1000.0 / mensagens, ns / 1e6 / salas / segundos);
    }

    /**
     * Etapa 308, ensaio concorrente: as mesmas 100 salas, com uma linha de execução para cada posição de celular
     * (7 ao mesmo tempo), todas mandando para todas as salas. Dentro do limite de 90 mensagens por segundo de cada
     * celular, nada se perde, nada se repete e a ordem de cada vaga se mantém. Ainda não passa por WebSocket de verdade.
     */
    @Test
    void cargaConcorrenteDeCemSalasMantemConteudoEOrdem() throws Exception {
        int salas = 100, celulares = 7, porCelular = GameSalaServiceImpl.MAX_POR_SEGUNDO - 10;
        List<Canal[]> controles = new ArrayList<>();
        List<Canal> telas = salasCheias(salas, celulares, controles);
        int[] antes = telas.stream().mapToInt(t -> t.recebidas.size()).toArray();

        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(celulares);
        java.util.concurrent.CountDownLatch largada = new java.util.concurrent.CountDownLatch(1);
        List<java.util.concurrent.Future<?>> tarefas = new ArrayList<>();
        try {
            for (int c = 0; c < celulares; c++) {
                int posicao = c;
                tarefas.add(pool.submit(() -> {
                    largada.await();
                    for (int k = 0; k < porCelular; k++) {
                        String entrada = entradaNumerada(k);
                        for (Canal[] daSala : controles) service.receber(daSala[posicao], entrada);
                    }
                    return null;
                }));
            }
            long inicio = System.nanoTime();
            largada.countDown();
            for (java.util.concurrent.Future<?> f : tarefas) f.get(60, java.util.concurrent.TimeUnit.SECONDS);
            long ns = System.nanoTime() - inicio;
            System.out.printf("carga-salas (concorrente, %d linhas): %d mensagens em %d ms de tempo de processamento medido%n",
                    celulares, (long) salas * celulares * porCelular, ns / 1_000_000);
        } finally {
            pool.shutdownNow();
        }
        for (int s = 0; s < salas; s++) {
            conferirEntradas(telas.get(s), antes[s], celulares, porCelular, "sala " + s);
            assertNull(telas.get(s).fechadoPor);
        }
        assertEquals(salas, service.salasAbertas());
    }

    @Test
    void limiteDeSalasAbertasSegura() {
        for (int s = 0; s < GameSalaServiceImpl.MAX_SALAS; s++) {
            long dono = 50_000L + s;
            como(dono, () -> service.criar("bombas"));
        }
        assertEquals(GameSalaServiceImpl.MAX_SALAS, service.salasAbertas());
        assertThrows(ConflitoException.class, () -> como(99_999L, () -> service.criar("bombas")));
    }
    @Test
    void contratoNativoVersionadoIgualNoIngressoEWebsocketSemDuplicarSala() throws Exception {
        GameSalaDto primeiro = como(1, () -> service.criar("bombas"));
        Canal anterior = conectar(primeiro, "anterior");
        GameSalaDto segundo = como(1, () -> service.criar("bombas"));
        assertEquals(1, service.salasAbertas());
        assertNotEquals(primeiro.getCodigo(), segundo.getCodigo());
        assertEquals("Quem hospeda abriu outra sala", anterior.fechadoPor);
        assertEquals(1, segundo.getContrato().versao());
        assertEquals("nativo", segundo.getContrato().protocolo());
        assertEquals("anfitriao", segundo.getContrato().autoridade());
        assertEquals(8, segundo.getContrato().vagas());
        assertEquals(12, segundo.getContrato().espectadores());
        Canal tela = conectar(segundo, "tela");
        JsonNode boasVindas = mapper.readTree(tela.recebidas.get(0));
        assertEquals(mapper.valueToTree(segundo.getContrato()), boasVindas.get("contrato"));
        GameSalaDto outraPessoa = como(2, () -> service.criar("bombas"));
        assertEquals(2, service.salasAbertas());
        assertNotEquals(segundo.getCodigo(), outraPessoa.getCodigo());
        service.receber(tela, "{\"t\":\"fase\",\"emPartida\":true}");
        GameSalaDto espectador = como(3, () -> service.entrar(segundo.getCodigo(), true));
        assertTrue(espectador.isEspectador());
        assertEquals(segundo.getContrato(), espectador.getContrato());
        Canal canal = conectar(espectador, "espectador");
        int antes = tela.recebidas.size();
        service.receber(canal, "{\"t\":\"entrada\",\"d\":{\"a\":true}}");
        assertEquals(antes, tela.recebidas.size());
    }
    @Test
    void contratoSnesSeparaAutoridadeDeEntradasDaSimulacaoEReutilizaSala() throws Exception {
        service = new GameSalaServiceImpl(autorizacao, avatares, mapper, relogio, new SecureRandom(), biblioteca, true, banimentos);
        when(biblioteca.hashDoCartucho(CARTUCHO)).thenReturn(Optional.of(ROM));
        GameSalaDto entrada = como(1, () -> service.criar("sn-" + CARTUCHO));
        GameSalaDto repetida = como(1, () -> service.criar("sn-" + CARTUCHO));
        assertEquals(entrada.getCodigo(), repetida.getCodigo());
        assertEquals(1, service.salasAbertas());
        assertEquals("snes", repetida.getContrato().protocolo());
        assertEquals("servidor-entradas", repetida.getContrato().autoridade());
        assertEquals(5, repetida.getContrato().vagas());
        Canal tela = conectar(repetida, "snes");
        assertEquals(mapper.valueToTree(repetida.getContrato()), mapper.readTree(tela.recebidas.get(0)).get("contrato"));
    }

    @Test
    void salaWilddrawPrivadaExigeConviteValidoMasMantemVagaNaReconexao() throws Exception {
        var host = como(1, () -> service.criar("limiar"));
        var tela = conectar(host, "wd-host-privado");
        assertEquals(1, como(8, service::salasNativas).size());
        var reservado = como(1, () -> service.alterarPrivacidade(host.getCodigo(), true));
        assertTrue(reservado.isPrivada()); assertTrue(reservado.isSuportada());
        String convite = reservado.getConvite();
        assertNotNull(convite); assertEquals(22, convite.length()); assertFalse(reservado.toString().contains(convite));
        assertEquals(relogio.instant().plus(Duration.ofMinutes(10)), Instant.parse(reservado.getExpiraEm()));
        assertTrue(como(8, service::salasNativas).isEmpty());
        assertThrows(NaoEncontradoException.class, () -> como(2, () -> service.privacidade(host.getCodigo())));
        assertThrows(NaoEncontradoException.class, () -> como(2, () -> service.renovarConvite(host.getCodigo())));
        assertThrows(NaoEncontradoException.class, () -> como(2, () -> service.alterarPrivacidade(host.getCodigo(), false)));
        assertThrows(NaoEncontradoException.class, () -> como(2, () -> service.entrar(host.getCodigo())));
        assertThrows(NaoEncontradoException.class, () -> como(2, () -> service.entrar(host.getCodigo(), "A".repeat(22))));
        var ingresso = como(2, () -> service.entrar(host.getCodigo(), convite));
        assertEquals(1, ingresso.getVaga());
        var visita = conectar(ingresso, "wd-guest-privado");
        assertTrue(tela.recebidas.stream().noneMatch(m -> m.contains(convite)));
        assertTrue(visita.recebidas.stream().noneMatch(m -> m.contains(convite)));
        String novo = como(1, () -> service.renovarConvite(host.getCodigo())).getConvite();
        assertNotEquals(convite, novo);
        assertThrows(NaoEncontradoException.class, () -> como(3, () -> service.entrar(host.getCodigo(), convite)));
        service.desconectar(visita);
        assertEquals(ingresso.getVaga(), como(2, () -> service.entrar(host.getCodigo())).getVaga());
        relogio.andar(Duration.ofMinutes(10));
        assertThrows(NaoEncontradoException.class, () -> como(3, () -> service.entrar(host.getCodigo(), novo)));
        assertNull(como(1, () -> service.privacidade(host.getCodigo())).getConvite());
        assertEquals(0, como(1, () -> service.entrar(host.getCodigo())).getVaga());
        assertFalse(como(1, () -> service.alterarPrivacidade(host.getCodigo(), false)).isPrivada());
        assertEquals(1, como(8, service::salasNativas).size());
        assertEquals(2, como(3, () -> service.entrar(host.getCodigo())).getVaga());
        assertNotEquals(novo, como(1, () -> service.alterarPrivacidade(host.getCodigo(), true)).getConvite());
    }

    @Test
    void convidadosRespeitamOitoVagasMesmoComCelularesDesconectados() {
        var host = como(1, () -> service.criar("limiar"));
        conectar(host, "wd-host-capacidade");
        var conv = como(1, () -> service.alterarPrivacidade(host.getCodigo(), true)).getConvite();
        for (int uid = 2; uid <= 8; uid++) {
            assertEquals(uid - 1, como(uid, () -> service.entrar(host.getCodigo(), conv)).getVaga());
        }
        assertThrows(ConflitoException.class, () -> como(9, () -> service.entrar(host.getCodigo(), conv)));
        assertEquals(7, como(8, () -> service.entrar(host.getCodigo())).getVaga());
        como(1, () -> service.alterarPrivacidade(host.getCodigo(), false));
        assertEquals(8, como(9, service::salasNativas).get(0).getJogadores());
        assertEquals(1, como(9, service::salasNativas).get(0).getNomesJogadores().size());
    }

    @Test
    void outrosJogosMantemFluxoAnteriorEConviteNaoVazaEntreSalas() {
        var host = como(1, () -> service.criar("kart"));
        conectar(host, "kart-host-privacidade");
        assertFalse(como(1, () -> service.privacidade(host.getCodigo())).isSuportada());
        assertThrows(NaoEncontradoException.class, () -> como(1, () -> service.alterarPrivacidade(host.getCodigo(), true)));
        assertEquals(1, como(2, () -> service.entrar(host.getCodigo())).getVaga());
        var uma = como(4, () -> service.criar("limiar"));
        var outra = como(5, () -> service.criar("limiar"));
        String convite = como(4, () -> service.alterarPrivacidade(uma.getCodigo(), true)).getConvite();
        como(5, () -> service.alterarPrivacidade(outra.getCodigo(), true));
        assertThrows(NaoEncontradoException.class, () -> como(6, () -> service.entrar(outra.getCodigo(), convite)));
        assertEquals(1, como(6, () -> service.entrar(uma.getCodigo(), convite)).getVaga());
    }
    @Test
    void wilddrawNaoReciclaVagaDeOutraContaDurantePartida() {
        var host = como(1, () -> service.criar("limiar"));
        var tela = conectar(host, "wd-host-entrada-segura");
        var um = como(2, () -> service.entrar(host.getCodigo()));
        var visitante = conectar(um, "wd-convidado-1");
        var antigo = como(2, () -> service.entrar(host.getCodigo()));
        service.receber(tela, "{\"t\":\"fase\",\"emPartida\":true}");
        service.receber(visitante, "{\"t\":\"sair\"}");
        var dois = como(3, () -> service.entrar(host.getCodigo()));
        assertEquals(2, dois.getVaga());
        var invasor = conectar(antigo, "wd-bilhete-invalidado");
        assertNotNull(invasor.fechadoPor);
        var mesmo = como(2, () -> service.entrar(host.getCodigo()));
        assertEquals(1, mesmo.getVaga());
        var voltou = conectar(mesmo, "wd-convidado-1-volta");
        service.receber(voltou, "{\"t\":\"sair\"}");
        service.receber(tela, "{\"t\":\"fase\",\"emPartida\":false}");
        assertEquals(1, como(4, () -> service.entrar(host.getCodigo())).getVaga());
    }

    @Test
    void avisoWilddrawPrivadoSomenteParaContaQueOptouPorReceber() {
        var host=como(1,()->service.criar("limiar"));
        conectar(host,"aviso-host");
        var token=como(1,()->service.alterarPrivacidade(host.getCodigo(),true)).getConvite();
        assertFalse(como(2,service::consultarAvisosWilddraw).path("habilitado").asBoolean());
        var preferencia=como(2,()->service.preferenciaAvisosWilddraw(true));
        String destino=preferencia.path("codigoReceber").asText();
        assertEquals(22,destino.length());
        assertEquals(destino,como(2,()->service.preferenciaAvisosWilddraw(true)).path("codigoReceber").asText());
        assertThrows(NaoEncontradoException.class,()->como(3,()->service.convidarAvisoWilddraw(host.getCodigo(),destino)));
        assertTrue(como(1,()->service.convidarAvisoWilddraw(host.getCodigo(),destino)).path("enviado").asBoolean());
        var lista=como(2,service::consultarAvisosWilddraw).path("avisos");
        assertEquals(1,lista.size());assertFalse(lista.toString().contains(token));assertFalse(lista.toString().contains(host.getCodigo()));
        String id=lista.get(0).path("id").asText();
        assertTrue(como(3,service::consultarAvisosWilddraw).path("avisos").isEmpty());
        assertThrows(NaoEncontradoException.class,()->como(3,()->service.aceitarAvisoWilddraw(id)));
        assertTrue(como(3,()->service.dispensarAvisoWilddraw(id)).path("avisos").isEmpty());
        var convite=como(2,()->service.aceitarAvisoWilddraw(id));
        assertEquals(host.getCodigo(),convite.path("codigo").asText());assertEquals(token,convite.path("convite").asText());
        assertEquals(convite,como(2,()->service.aceitarAvisoWilddraw(id)));
        var ingresso=como(2,()->service.entrar(convite.path("codigo").asText(),convite.path("convite").asText()));
        assertEquals(1,ingresso.getVaga());
        assertEquals(1,como(2,service::consultarAvisosWilddraw).path("avisos").size());
        var invalido=new Canal("aviso-invalido");
        service.conectar("bilhete-invalido",invalido);
        assertNotNull(invalido.fechadoPor);
        assertEquals(convite,como(2,()->service.aceitarAvisoWilddraw(id)));
        assertNull(conectar(ingresso,"aviso-admitido").fechadoPor);
        assertTrue(como(2,service::consultarAvisosWilddraw).path("avisos").isEmpty());
        assertThrows(NaoEncontradoException.class,()->como(2,()->service.aceitarAvisoWilddraw(id)));
        como(1,()->service.convidarAvisoWilddraw(host.getCodigo(),destino));
        assertTrue(como(2,service::consultarAvisosWilddraw).path("avisos").isEmpty());
    }

    @Test
    void avisoWilddrawExpiraComConviteRotacionadoOuOptOutSemSpam() {
        var host=como(1,()->service.criar("limiar"));conectar(host,"aviso-host-2");
        var destino=como(2,()->service.preferenciaAvisosWilddraw(true)).path("codigoReceber").asText();
        como(1,()->service.alterarPrivacidade(host.getCodigo(),true));
        como(1,()->service.convidarAvisoWilddraw(host.getCodigo(),destino));
        como(1,()->service.convidarAvisoWilddraw(host.getCodigo(),destino));
        var lista=como(2,service::consultarAvisosWilddraw).path("avisos");assertEquals(1,lista.size());
        String id=lista.get(0).path("id").asText();
        var novoToken=como(1,()->service.renovarConvite(host.getCodigo())).getConvite();
        assertTrue(como(2,service::consultarAvisosWilddraw).path("avisos").isEmpty());
        assertThrows(NaoEncontradoException.class,()->como(2,()->service.aceitarAvisoWilddraw(id)));
        como(1,()->service.convidarAvisoWilddraw(host.getCodigo(),destino));
        var renovados=como(2,service::consultarAvisosWilddraw).path("avisos");
        assertEquals(1,renovados.size());assertEquals(id,renovados.get(0).path("id").asText());
        assertEquals(novoToken,como(2,()->service.aceitarAvisoWilddraw(id)).path("convite").asText());
        como(2,()->service.preferenciaAvisosWilddraw(false));
        assertThrows(ConflitoException.class,()->como(1,()->service.convidarAvisoWilddraw(host.getCodigo(),destino)));
        assertNotEquals(destino,como(2,()->service.preferenciaAvisosWilddraw(true)).path("codigoReceber").asText());
        relogio.andar(Duration.ofMinutes(11));
        assertTrue(como(2,service::consultarAvisosWilddraw).path("avisos").isEmpty());
    }

    @Test
    void avisoWilddrawLimitaEnviosERecusaSalaFechada() {
        var host=como(1,()->service.criar("limiar"));var tela=conectar(host,"aviso-host-3");
        var destino=como(2,()->service.preferenciaAvisosWilddraw(true)).path("codigoReceber").asText();
        for(int i=0;i<5;i++)como(1,()->service.convidarAvisoWilddraw(host.getCodigo(),destino));
        assertThrows(ConflitoException.class,()->como(1,()->service.convidarAvisoWilddraw(host.getCodigo(),destino)));
        var lista=como(2,service::consultarAvisosWilddraw).path("avisos");assertEquals(1,lista.size());
        String id=lista.get(0).path("id").asText();
        service.receber(tela,"{\"t\":\"fechar\"}");
        assertTrue(como(2,service::consultarAvisosWilddraw).path("avisos").isEmpty());
        assertThrows(NaoEncontradoException.class,()->como(2,()->service.aceitarAvisoWilddraw(id)));
    }

    @Test
    void wilddrawValidaIntencaoNormalizaDiagonalEIgnoraComandoRepetido() throws Exception {
        GameSalaDto sala = como(1, () -> service.criar("limiar"));
        Canal host = conectar(sala, "host-wd");
        Canal a = conectar(como(2, () -> service.entrar(sala.getCodigo())), "a-wd");
        Canal b = conectar(como(3, () -> service.entrar(sala.getCodigo())), "b-wd");
        String d = "{\"x\":\"direita\",\"a\":true,\"b\":false,\"p\":true,\"eixoX\":1,\"eixoY\":1}";
        String msg = "{\"t\":\"entrada\",\"n\":0,\"vaga\":0,\"d\":" + d + "}";
        service.receber(a, msg);
        JsonNode chegou = ultima(host);
        assertEquals(1, chegou.path("vaga").asInt());
        assertTrue(chegou.path("wd").asBoolean());
        assertTrue(chegou.path("d").path("a").asBoolean());
        assertFalse(chegou.path("d").path("p").asBoolean());
        assertEquals(1, Math.hypot(chegou.path("d").path("eixoX").asDouble(), chegou.path("d").path("eixoY").asDouble()), 1e-9);
        int antes = host.recebidas.size();
        service.receber(a, msg);
        service.receber(a, "{\"t\":\"entrada\",\"d\":" + d + "}");
        service.receber(a, "{\"t\":\"entrada\",\"n\":1,\"d\":{\"x\":\"direita\",\"a\":true,\"b\":false,\"p\":false,\"dano\":999}}");
        service.receber(a, "{\"t\":\"entrada\",\"n\":1,\"d\":{\"x\":\"direita\",\"a\":1,\"b\":false,\"p\":false}}");
        service.receber(a, "{\"t\":\"entrada\",\"n\":1,\"d\":{\"x\":\"cima\",\"a\":false,\"b\":false,\"p\":false,\"eixoX\":8,\"eixoY\":0}}");
        assertEquals(antes, host.recebidas.size());
        service.receber(b, msg);
        assertEquals(2, ultima(host).path("vaga").asInt());
        service.receber(a, "{\"t\":\"entrada\",\"n\":1,\"d\":{\"x\":null,\"a\":false,\"b\":false,\"p\":false,\"eixoX\":1,\"eixoY\":1}}");
        assertEquals(0, ultima(host).path("d").path("eixoX").asDouble(), 0);
        service.receber(a, "{\"t\":\"ping\",\"n\":12}");
        assertEquals("pong", ultima(a).path("t").asText());
        assertEquals(12, ultima(a).path("n").asInt());
        Canal reconectado = conectar(como(2, () -> service.entrar(sala.getCodigo())), "a-wd-retorno");
        int ultimaAntes = host.recebidas.size();
        service.receber(a, msg);
        assertEquals(ultimaAntes, host.recebidas.size());
        service.receber(reconectado, msg);
        assertEquals(1, ultima(host).path("vaga").asInt());
    }

    @Test
    void wilddrawAceitaControleLegadoSemSequenciaERecusaCamposNaoSemanticos() throws Exception {
        ObjectMapper m = new ObjectMapper();
        assertNotNull(GameSalaEntradaWilddraw.normalizar(m.readTree("{\"x\":\"cima\",\"a\":false,\"b\":true,\"p\":false}"), m));
        assertNull(GameSalaEntradaWilddraw.normalizar(m.readTree("{\"x\":\"teleporte\",\"a\":true,\"b\":false,\"p\":false}"), m));
        assertNull(GameSalaEntradaWilddraw.normalizar(m.readTree("{\"x\":null,\"a\":true,\"b\":false,\"p\":false,\"eixoX\":0.2}"), m));
        assertNull(GameSalaEntradaWilddraw.normalizar(m.readTree("{\"x\":null,\"a\":true,\"b\":false,\"p\":false,\"moedas\":100}"), m));
    }
    @Test
    void wilddrawUmaSalaPorContaReataMesmaVagaEInvalidaBilheteAntigo() throws Exception {
        var host=como(1,()->service.criar("limiar"));
        var tela=conectar(host,"wd-uma-conta-host");
        var outro=como(3,()->service.criar("limiar"));
        var outraTela=conectar(outro,"wd-outra-conta-host");
        var convidado=como(2,()->service.entrar(host.getCodigo()));
        var p2=conectar(convidado,"wd-uma-conta-p2");
        // Abrir sala como anfitriao quando ja participa de outra nao pode retornar vaga de convidado ao cliente host.
        assertThrows(ConflitoException.class,()->como(2,()->service.criar("limiar")));
        var pendente=como(2,()->service.entrar(host.getCodigo()));
        var novo=como(2,()->service.entrar(host.getCodigo()));
        assertEquals(host.getCodigo(),novo.getCodigo());
        assertEquals(convidado.getVaga(),novo.getVaga());
        assertNull(tela.fechadoPor);assertNull(outraTela.fechadoPor);assertNull(p2.fechadoPor);
        assertThrows(ConflitoException.class,()->como(2,()->service.entrar(outro.getCodigo())));
        var expirado=conectar(pendente,"wd-bilhete-antigo");
        assertNotNull(expirado.fechadoPor);assertNull(p2.fechadoPor);
        var p2b=conectar(novo,"wd-uma-conta-p2-novo");
        assertEquals("Conectado em outro aparelho",p2.fechadoPor);
        service.desconectar(p2);
        assertNull(p2b.fechadoPor);
        var hostB=como(1,()->service.criar("limiar"));
        assertEquals(host.getCodigo(),hostB.getCodigo());assertEquals(0,hostB.getVaga());
        var novaTela=conectar(hostB,"wd-host-outro-aparelho");
        assertEquals("Conectado em outro aparelho",tela.fechadoPor);assertNull(p2b.fechadoPor);
        service.receber(p2b,"{\"t\":\"sair\"}");
        var novoGrupo=como(2,()->service.entrar(outro.getCodigo()));
        assertEquals(outro.getCodigo(),novoGrupo.getCodigo());
        assertNull(novaTela.fechadoPor);assertNull(outraTela.fechadoPor);
    }

    @Test
    void wilddrawReservaExpiradaNaoRecebeComandosEOutraContaContinua() throws Exception {
        var reserva=mock(WilddrawSalaReserva.class);
        var conflito=new java.util.concurrent.atomic.AtomicBoolean(false);
        when(reserva.reservar(org.mockito.ArgumentMatchers.anyLong(),org.mockito.ArgumentMatchers.any(java.util.UUID.class),org.mockito.ArgumentMatchers.any(Instant.class)))
            .thenAnswer(i->{long u=i.getArgument(0);Instant agora=i.getArgument(2);
                if(u==2&&conflito.get())throw new ConflitoException("WILDDRAW_PARTIDA_ATIVA","Outra partida ativa.");
                return agora.plus(WilddrawSalaReserva.VALIDADE);});
        service.definirReservaWilddraw(reserva);
        var host=como(1,()->service.criar("limiar"));var tela=conectar(host,"res-host");
        var outro=como(2,()->service.entrar(host.getCodigo()));var p2=conectar(outro,"res-p2");
        var p3=conectar(como(3,()->service.entrar(host.getCodigo())),"res-p3");
        relogio.andar(Duration.ofSeconds(60));
        conflito.set(true);
        service.receber(p2,"{\"t\":\"ping\"}");
        assertEquals("Reserva Wilddraw expirada",p2.fechadoPor);
        assertNull(tela.fechadoPor);assertNull(p3.fechadoPor);
        service.receber(p3,"{\"t\":\"ping\"}");assertEquals("pong",ultima(p3).path("t").asText());
        assertThrows(ConflitoException.class,()->como(2,()->service.entrar(host.getCodigo())));
    }
    @Test
    void wilddrawBilhetePendenteExpiradoLiberaReservaSemBloquearConta() {
        var reserva=mock(WilddrawSalaReserva.class);
        when(reserva.reservar(anyLong(),org.mockito.ArgumentMatchers.any(java.util.UUID.class),
                org.mockito.ArgumentMatchers.any(Instant.class)))
                .thenAnswer(a->a.<Instant>getArgument(2).plus(WilddrawSalaReserva.VALIDADE));
        service.definirReservaWilddraw(reserva);
        var host=como(1,()->service.criar("limiar"));
        var tela=conectar(host,"pendente-host");
        var pendente=como(2,()->service.entrar(host.getCodigo()));
        var admitido=conectar(como(3,()->service.entrar(host.getCodigo())),"admitido");
        service.desconectar(admitido);
        relogio.andar(Duration.ofSeconds(61));
        service.limpar();
        verify(reserva).liberar(org.mockito.ArgumentMatchers.eq(2L),org.mockito.ArgumentMatchers.any(java.util.UUID.class));
        verify(reserva,org.mockito.Mockito.never()).liberar(org.mockito.ArgumentMatchers.eq(3L),org.mockito.ArgumentMatchers.any(java.util.UUID.class));
        assertNotNull(conectar(pendente,"pendente-expirado").fechadoPor);
        assertNull(tela.fechadoPor);
        assertEquals(1,como(4,()->service.entrar(host.getCodigo())).getVaga());
        assertEquals(2,como(3,()->service.entrar(host.getCodigo())).getVaga());
        assertNotEquals(host.getCodigo(),como(2,()->service.criar("limiar")).getCodigo());
    }

    @Test
    void wilddrawPendenteEmPartidaPreservaVagaEEspectadorExpiradoLiberaReserva() {
        var reserva=mock(WilddrawSalaReserva.class);
        when(reserva.reservar(anyLong(),org.mockito.ArgumentMatchers.any(java.util.UUID.class),
                org.mockito.ArgumentMatchers.any(Instant.class)))
                .thenAnswer(a->a.<Instant>getArgument(2).plus(WilddrawSalaReserva.VALIDADE));
        service.definirReservaWilddraw(reserva);
        var host=como(1,()->service.criar("limiar"));
        var tela=conectar(host,"pendente-partida-host");
        assertEquals(1,como(2,()->service.entrar(host.getCodigo())).getVaga());
        service.receber(tela,"{\"t\":\"fase\",\"emPartida\":true}");
        assertEquals(8,como(3,()->service.entrar(host.getCodigo(),true)).getVaga());
        relogio.andar(Duration.ofSeconds(61));
        service.limpar();
        verify(reserva).liberar(org.mockito.ArgumentMatchers.eq(2L),org.mockito.ArgumentMatchers.any(java.util.UUID.class));
        verify(reserva).liberar(org.mockito.ArgumentMatchers.eq(3L),org.mockito.ArgumentMatchers.any(java.util.UUID.class));
        assertNull(tela.fechadoPor);
        assertEquals(2,como(4,()->service.entrar(host.getCodigo())).getVaga());
        assertEquals(8,como(5,()->service.entrar(host.getCodigo(),true)).getVaga());
        assertNotEquals(host.getCodigo(),como(2,()->service.criar("limiar")).getCodigo());
        assertNotEquals(host.getCodigo(),como(3,()->service.criar("limiar")).getCodigo());
    }

    @Test
    void consultasDeSalaNaoLiberamNemRenovamReservaPersistida() {
        var reserva=mock(WilddrawSalaReserva.class);
        when(reserva.reservar(anyLong(),org.mockito.ArgumentMatchers.any(java.util.UUID.class),
                org.mockito.ArgumentMatchers.any(Instant.class)))
                .thenAnswer(a->a.<Instant>getArgument(2).plus(WilddrawSalaReserva.VALIDADE));
        service.definirReservaWilddraw(reserva);
        var host=como(1,()->service.criar("limiar"));
        conectar(host,"consulta-host");
        como(2,()->service.entrar(host.getCodigo()));
        assertEquals(2,como(1,service::salasNativas).get(0).getJogadores());
        relogio.andar(Duration.ofSeconds(61));
        org.mockito.Mockito.clearInvocations(reserva);
        var read=new br.com.nord_tool_backend.controller.read.GameSalaReadController(service);
        var lista=como(1,read::salasNativas);
        assertEquals("no-store",lista.getHeaders().getCacheControl());
        assertEquals(1,lista.getBody().getBody().get(0).getJogadores());
        assertEquals("no-store",como(1,()->read.privacidade(host.getCodigo())).getHeaders().getCacheControl());
        assertEquals("no-store",como(2,read::avisosWilddraw).getHeaders().getCacheControl());
        assertThrows(NaoEncontradoException.class,
                ()->como(1,()->read.quadrosSnes(host.getCodigo(),0,null)));
        org.mockito.Mockito.verifyNoInteractions(reserva);
        // Somente o job/comando pode liberar, sem recontar a vaga expirada.
        service.limpar();
        verify(reserva).liberar(org.mockito.ArgumentMatchers.eq(2L),org.mockito.ArgumentMatchers.any(java.util.UUID.class));
        assertEquals(1,como(1,service::salasNativas).get(0).getJogadores());
    }

    @Test
    void rotasDeSalaMantemEntradaLegadaEConvitePrivadoSemCache() {
        var read=new br.com.nord_tool_backend.controller.read.GameSalaReadController(service);
        var write=new br.com.nord_tool_backend.controller.write.GameSalaWriteController(service);
        var host=como(1,()->service.criar("limiar"));
        conectar(host,"rota-host");
        var entradaLegada=como(2,()->write.entrar(host.getCodigo(),false,null));
        assertEquals("no-store",entradaLegada.getHeaders().getCacheControl());
        assertEquals(1,entradaLegada.getBody().getBody().getVaga());
        var privacidade=como(1,()->write.alterarPrivacidade(host.getCodigo(),true));
        assertEquals("no-store",privacidade.getHeaders().getCacheControl());
        assertTrue(privacidade.getBody().getBody().isPrivada());
        assertThrows(NaoEncontradoException.class,()->como(3,()->read.privacidade(host.getCodigo())));
        assertThrows(NaoEncontradoException.class,()->como(3,()->write.entrar(host.getCodigo(),false,null)));
        var form=new br.com.nord_tool_backend.form.GameSalaEntradaForm();
        form.setConvite(privacidade.getBody().getBody().getConvite());
        var entrada=como(3,()->write.entrar(host.getCodigo(),false,form));
        assertEquals("no-store",entrada.getHeaders().getCacheControl());
        assertEquals(2,entrada.getBody().getBody().getVaga());
    }

    @Test
    void checkpointWilddrawSomenteHostCompletoETransferenciaSemVazarAosOutros() throws Exception {
        var host=como(1,()->service.criar("limiar"));
        var tela=conectar(host,"checkpoint-host");
        var guest=conectar(como(2,()->service.entrar(host.getCodigo())),"checkpoint-guest");
        service.receber(tela,"{\"t\":\"fase\",\"emPartida\":true}");
        var semSave=conectar(como(1,()->service.criar("limiar")),"checkpoint-sem-save");
        assertEquals("Aguardando checkpoint Wilddraw do anfitrião",semSave.fechadoPor);
        assertNull(tela.fechadoPor);assertNull(guest.fechadoPor);
        String id=java.util.UUID.randomUUID().toString(),dados="AAAA";
        service.receber(guest,"{\"t\":\"wd-checkpoint-inicio\",\"id\":\""+id+"\",\"partes\":1,\"tamanho\":4}");
        service.receber(tela,"{\"t\":\"wd-checkpoint-inicio\",\"id\":\""+id+"\",\"partes\":1,\"tamanho\":4}");
        service.receber(tela,"{\"t\":\"wd-checkpoint-parte\",\"id\":\""+id+"\",\"i\":0,\"d\":\""+dados+"\"}");
        service.receber(tela,"{\"t\":\"wd-checkpoint-fim\",\"id\":\""+id+"\"}");
        assertEquals("wd-checkpoint-ok",ultima(tela).path("t").asText());
        assertFalse(guest.recebidas.stream().anyMatch(x->x.contains("wd-retomar")||x.contains("checkpoint-ok")));
        relogio.andar(Duration.ofSeconds(4));
        String incompleto=java.util.UUID.randomUUID().toString();
        service.receber(tela,"{\"t\":\"wd-checkpoint-inicio\",\"id\":\""+incompleto+"\",\"partes\":1,\"tamanho\":4}");
        var novo=conectar(como(1,()->service.criar("limiar")),"checkpoint-host-novo");
        assertEquals("Conectado em outro aparelho",tela.fechadoPor);assertNull(guest.fechadoPor);
        assertTrue(novo.recebidas.stream().anyMatch(x->x.contains("wd-retomar-fim")&&x.contains(id)));
        assertFalse(novo.recebidas.stream().anyMatch(x->x.contains(incompleto)));
        service.receber(tela,"{\"t\":\"wd-checkpoint-fim\",\"id\":\""+incompleto+"\"}");
        assertFalse(novo.recebidas.stream().anyMatch(x->x.contains(incompleto)));
        assertFalse(guest.recebidas.stream().anyMatch(x->x.contains("wd-retomar")));
    }

    @Test
    void wilddrawEspectadorPrivadoPromovidoMantemReservaEDesocupaFilaAoSair() throws Exception {
        var reserva = mock(WilddrawSalaReserva.class);
        when(reserva.reservar(anyLong(), org.mockito.ArgumentMatchers.any(java.util.UUID.class),
                org.mockito.ArgumentMatchers.any(Instant.class)))
                .thenAnswer(a -> a.<Instant>getArgument(2).plus(WilddrawSalaReserva.VALIDADE));
        service.definirReservaWilddraw(reserva);
        var host = como(1, () -> service.criar("limiar"));
        var tela = conectar(host, "privado-wd-espectador-host");
        String convite = como(1, () -> service.alterarPrivacidade(host.getCodigo(), true)).getConvite();
        service.receber(tela, "{\"t\":\"fase\",\"emPartida\":true}");
        assertThrows(NaoEncontradoException.class, () -> como(2, () -> service.entrar(host.getCodigo(), true)));
        var ingresso = como(2, () -> service.entrar(host.getCodigo(), convite, true));
        assertEquals(8, ingresso.getVaga());
        var espectador = conectar(ingresso, "privado-wd-espectador");
        var segundo = conectar(como(3, () -> service.entrar(host.getCodigo(), convite, true)), "privado-wd-espectador-sai");
        service.receber(segundo, "{\"t\":\"sair\"}");
        assertEquals(9, como(4, () -> service.entrar(host.getCodigo(), convite, true)).getVaga());
        service.receber(tela, "{\"t\":\"fase\",\"emPartida\":false}");
        assertTrue(espectador.recebidas.stream().anyMatch(x -> x.contains("\"t\":\"vaga\"") && x.contains("\"vaga\":1")));
        verify(reserva, org.mockito.Mockito.never()).liberar(org.mockito.ArgumentMatchers.eq(2L),
                org.mockito.ArgumentMatchers.any(java.util.UUID.class));
        assertEquals(1, como(2, () -> service.entrar(host.getCodigo())).getVaga());
    }
    @Test
    void diretorioNativoMostraModoValidadoContratoEIgnoraModoEnviadoPorConvidado() {
        GameSalaDto sala = como(1, () -> service.criar("kart"));
        Canal tela = conectar(sala, "tela");
        Canal outro = conectar(como(2, () -> service.entrar(sala.getCodigo())), "outro");
        service.receber(tela, "{\"t\":\"fase\",\"emPartida\":true,\"modo\":\"voltas\"}");
        var item = como(1, service::salasNativas).get(0);
        assertEquals("voltas", item.getModo());
        assertEquals(sala.getContrato(), item.getContrato());
        service.receber(outro, "{\"t\":\"fase\",\"emPartida\":true,\"modo\":\"falso\"}");
        assertEquals("voltas", como(1, service::salasNativas).get(0).getModo());
        service.receber(tela, "{\"t\":\"fase\",\"emPartida\":true,\"modo\":\"<script>\"}");
        assertNull(como(1, service::salasNativas).get(0).getModo());
        service.receber(tela, "{\"t\":\"fase\",\"emPartida\":false,\"modo\":\"voltas\"}");
        assertNull(como(1, service::salasNativas).get(0).getModo());
    }
    @Test
    void nativoReconectaAnfitriaoNaMesmaVagaEExpiraSeAusenteMesmoComPings() throws Exception {
        GameSalaDto sala = como(1, () -> service.criar("bombas"));
        Canal host = conectar(sala, "host");
        Canal jogador = conectar(como(2, () -> service.entrar(sala.getCodigo())), "jogador");
        service.desconectar(host);
        relogio.andar(Duration.ofSeconds(299));
        service.receber(jogador, "{\"t\":\"ping\"}");
        service.limpar();
        assertEquals(1, service.salasAbertas());
        GameSalaDto retorno = como(1, () -> service.entrar(sala.getCodigo()));
        assertEquals(0, retorno.getVaga());
        Canal host2 = conectar(retorno, "host2");
        relogio.andar(Duration.ofSeconds(2));
        service.limpar();
        assertEquals(1, service.salasAbertas(), "reconectar reinicia prazo");
        service.desconectar(host2);
        relogio.andar(Duration.ofSeconds(299));
        GameSalaDto bilheteAtrasado = como(1, () -> service.entrar(sala.getCodigo()));
        relogio.andar(Duration.ofSeconds(1));
        Canal host3 = conectar(bilheteAtrasado, "host3");
        assertEquals("Sala encerrada por ausência do anfitrião", host3.fechadoPor);
        assertEquals("fechada", ultima(jogador).path("t").asString());
        assertEquals(0, service.salasAbertas());
        assertTrue(service.bilhetesGuardados().isEmpty());
    }
    @Test
    void wilddrawAusenciaDoHostExpiraSemGETLiberarReservaECheckpointPrivadoContinuaAtePrazo() throws Exception {
        var reserva=mock(WilddrawSalaReserva.class);
        when(reserva.reservar(anyLong(),org.mockito.ArgumentMatchers.any(java.util.UUID.class),
                org.mockito.ArgumentMatchers.any(Instant.class)))
                .thenAnswer(a->a.<Instant>getArgument(2).plus(WilddrawSalaReserva.VALIDADE));
        service.definirReservaWilddraw(reserva);
        var host=como(1,()->service.criar("limiar"));
        var tela=conectar(host,"ausente-wd-host");
        String convite=como(1,()->service.alterarPrivacidade(host.getCodigo(),true)).getConvite();
        var guest=conectar(como(2,()->service.entrar(host.getCodigo(),convite,false)),"ausente-wd-guest");
        service.receber(tela,"{\"t\":\"fase\",\"emPartida\":true}");
        String id=java.util.UUID.randomUUID().toString();
        service.receber(tela,"{\"t\":\"wd-checkpoint-inicio\",\"id\":\""+id+"\",\"partes\":1,\"tamanho\":4}");
        service.receber(tela,"{\"t\":\"wd-checkpoint-parte\",\"id\":\""+id+"\",\"i\":0,\"d\":\"AAAA\"}");
        service.receber(tela,"{\"t\":\"wd-checkpoint-fim\",\"id\":\""+id+"\"}");
        service.desconectar(tela);
        relogio.andar(Duration.ofSeconds(299));
        service.receber(guest,"{\"t\":\"ping\"}");
        assertNull(guest.fechadoPor);
        var retorno=como(1,()->service.entrar(host.getCodigo()));
        assertEquals(0,retorno.getVaga());
        var host2=conectar(retorno,"ausente-wd-retorno");
        assertTrue(host2.recebidas.stream().anyMatch(x->x.contains("wd-retomar-fim")&&x.contains(id)));
        assertFalse(guest.recebidas.stream().anyMatch(x->x.contains("wd-retomar")));
        service.desconectar(host2);
        relogio.andar(Duration.ofSeconds(299));
        service.receber(guest,"{\"t\":\"ping\"}");
        relogio.andar(Duration.ofSeconds(1));
        org.mockito.Mockito.clearInvocations(reserva);
        assertTrue(como(3,service::salasNativas).isEmpty());
        org.mockito.Mockito.verifyNoInteractions(reserva);
        assertNull(guest.fechadoPor);
        service.limpar();
        assertEquals("Sala encerrada por ausência do anfitrião",guest.fechadoPor);
        verify(reserva).liberar(org.mockito.ArgumentMatchers.eq(1L),org.mockito.ArgumentMatchers.any(java.util.UUID.class));
        verify(reserva).liberar(org.mockito.ArgumentMatchers.eq(2L),org.mockito.ArgumentMatchers.any(java.util.UUID.class));
        assertEquals(0,service.salasAbertas());
    }
    @Test
    void difusaoPrivadaNaoVazaMaoFrotaOuQuadroParaTerceiros() throws Exception {
        for (String jogo : List.of("cartas", "truco", "naval", "domino", "tycoon", "limiar")) {
            GameSalaDto sala = como(1, () -> service.criar(jogo));
            Canal tela = conectar(sala, "t" + jogo);
            Canal p2 = conectar(como(2, () -> service.entrar(sala.getCodigo())), "p2" + jogo);
            Canal p3 = conectar(como(3, () -> service.entrar(sala.getCodigo())), "p3" + jogo);
            int antes = p3.recebidas.size();
            service.receber(tela, "{\"t\":\"todos\",\"d\":{\"k\":\"mao\",\"cartas\":[\"segredo\"]}}");
            service.receber(tela, "{\"t\":\"todos\",\"d\":{\"k\":\"quadro\",\"s\":{\"frotas\":[\"segredo\"]}}}");
            service.receber(tela, "{\"t\":\"todos\",\"d\":{\"k\":\"wd-retomar-parte\",\"d\":\"AAAA\"}}");
            assertEquals(antes, p3.recebidas.size());
            service.receber(tela, "{\"t\":\"todos\",\"d\":{\"k\":\"fase\",\"fase\":\"jogando\",\"mao\":[\"segredo\"],\"checkpoint\":\"AAAA\"}}");
            JsonNode publico = ultima(p3).path("d");
            assertEquals(2, publico.size());assertEquals("jogando", publico.path("fase").asString());
            assertFalse(publico.has("mao"));assertFalse(publico.has("checkpoint"));assertFalse(publico.has("checkpoint"));
            antes = p3.recebidas.size();
            service.receber(tela, "{\"t\":\"para\",\"vaga\":1,\"d\":{\"k\":\"mao\",\"cartas\":[\"segredo\"]}}");
            assertEquals("segredo", ultima(p2).path("d").path("cartas").get(0).asString());
            assertEquals(antes, p3.recebidas.size());
        }
    }
    @Test
    void reservaNativaSessentaSegundosSemRouboDeVagaDurantePartida() throws Exception {
        GameSalaDto sala = como(1, () -> service.criar("bombas"));
        Canal tela = conectar(sala, "tela");
        Canal p2 = conectar(como(2, () -> service.entrar(sala.getCodigo())), "p2");
        service.receber(tela, "{\"t\":\"fase\",\"emPartida\":true}");
        service.desconectar(p2);
        relogio.andar(Duration.ofSeconds(59));
        Canal retorno = conectar(como(2, () -> service.entrar(sala.getCodigo())), "p2-retorno");
        assertEquals(1, mapper.readTree(retorno.recebidas.get(0)).path("vaga").asInt());
        service.desconectar(retorno);
        relogio.andar(Duration.ofSeconds(59));
        GameSalaDto atrasado = como(2, () -> service.entrar(sala.getCodigo()));
        relogio.andar(Duration.ofSeconds(1));
        Canal recusado = conectar(atrasado, "atrasado");
        assertNotNull(recusado.fechadoPor);
        assertThrows(ConflitoException.class, () -> como(2, () -> service.entrar(sala.getCodigo())));
        assertEquals(2, como(3, () -> service.entrar(sala.getCodigo())).getVaga(), "nao toma vaga expirada ativa");
        service.receber(tela, "{\"t\":\"fase\",\"emPartida\":false}");
        assertEquals(1, como(4, () -> service.entrar(sala.getCodigo())).getVaga(), "lobby libera com seguranca");
    }
    @Test
    void saidaVoluntariaAtivaNaoPermiteOutroUsuarioReceberVagaPrivada() throws Exception {
        GameSalaDto sala = como(1, () -> service.criar("cartas"));
        Canal tela = conectar(sala, "tela");
        Canal p2 = conectar(como(2, () -> service.entrar(sala.getCodigo())), "p2");
        service.receber(tela, "{\"t\":\"fase\",\"emPartida\":true}");
        service.receber(p2, "{\"t\":\"sair\"}");
        assertThrows(ConflitoException.class, () -> como(2, () -> service.entrar(sala.getCodigo())));
        GameSalaDto novo = como(3, () -> service.entrar(sala.getCodigo()));
        assertEquals(2, novo.getVaga());
        Canal p3 = conectar(novo, "p3");
        int antes = p3.recebidas.size();
        service.receber(tela, "{\"t\":\"para\",\"vaga\":1,\"d\":{\"k\":\"mao\",\"cartas\":[\"segredo\"]}}");
        assertEquals(antes, p3.recebidas.size());
        service.receber(tela, "{\"t\":\"fase\",\"emPartida\":false}");
        assertEquals(1, como(4, () -> service.entrar(sala.getCodigo())).getVaga());
    }
    @Test
    void destinatarioPrivadoConfereIdentidadeMesmoDepoisDeReaproveitarVaga() throws Exception {
        GameSalaDto sala = como(1, () -> service.criar("cartas"));
        Canal tela = conectar(sala, "identidade-host");
        Canal antigo = conectar(como(2, () -> service.entrar(sala.getCodigo())), "identidade-antigo");
        service.receber(tela, "{\"t\":\"para\",\"vaga\":1,\"d\":{\"k\":\"mao\",\"cartas\":[\"legado\"]}}");
        assertEquals("legado", ultima(antigo).path("d").path("cartas").get(0).asString());
        service.receber(antigo, "{\"t\":\"sair\"}");
        Canal novo = conectar(como(3, () -> service.entrar(sala.getCodigo())), "identidade-novo");
        int antes = novo.recebidas.size();
        service.receber(tela, "{\"t\":\"para\",\"vaga\":1,\"d\":{\"k\":\"mao\",\"cartas\":[\"atrasada\"]}}");
        service.receber(tela, "{\"t\":\"para\",\"vaga\":1,\"destinoUsuario\":2,\"d\":{\"k\":\"mao\",\"cartas\":[\"atrasada\"]}}");
        service.receber(tela, "{\"t\":\"para\",\"vaga\":1,\"destinoUsuario\":\"3\",\"d\":{\"k\":\"mao\",\"cartas\":[\"invalida\"]}}");
        assertEquals(antes, novo.recebidas.size());
        service.receber(tela, "{\"t\":\"para\",\"vaga\":1,\"destinoUsuario\":3,\"d\":{\"k\":\"mao\",\"cartas\":[\"nova\"]}}");
        assertEquals("nova", ultima(novo).path("d").path("cartas").get(0).asString());
        service.receber(tela, "{\"t\":\"para\",\"vaga\":1,\"d\":{\"k\":\"fase\",\"fase\":\"lobby\",\"mao\":[\"atrasada\"]}}");
        assertEquals(2, ultima(novo).path("d").size());
        assertFalse(ultima(novo).path("d").has("mao"));
        int hostAntes = tela.recebidas.size();
        service.receber(antigo, "{\"t\":\"entrada\",\"d\":{\"a\":true}}");
        assertEquals(hostAntes, tela.recebidas.size());
    }
    @Test
    void espectadorRecebeSomenteProjecaoPublicaNaGeracaoCorreta() throws Exception {
        GameSalaDto sala=como(1,()->service.criar("bombas"));
        Canal tela=conectar(sala,"host-espectador");
        service.receber(tela,"{\"t\":\"fase\",\"emPartida\":true}");
        Canal espectador=conectar(como(2,()->service.entrar(sala.getCodigo(),true)),"espectador");
        JsonNode destino=ultima(tela).path("espectadoresVagas").get(0);
        assertEquals(8,destino.path("vaga").asInt());
        assertFalse(ultima(espectador).has("espectadoresVagas"));
        long ordem=destino.path("ordem").asLong(),conexao=destino.path("conexao").asLong();
        String prefixo="{\"t\":\"para\",\"vaga\":8,\"destinoOrdem\":"+ordem+",\"destinoConexao\":"+conexao+",\"d\":";
        int antes=espectador.recebidas.size();
        service.receber(tela,prefixo+"{\"k\":\"mao\",\"cartas\":[\"privada\"]}}");
        service.receber(tela,prefixo+"{\"k\":\"partida\",\"jogo\":\"cartas\",\"eu\":-1,\"vagas\":[]}}");
        service.receber(tela,prefixo+"{\"k\":\"quadro\",\"n\":0,\"s\":{\"jogadores\":[],\"bombas\":[]},\"m\":{\"fase\":\"jogando\"}}}");
        assertEquals(antes,espectador.recebidas.size());
        String partida="{\"k\":\"partida\",\"jogo\":\"bombas\",\"eu\":-1,\"modo\":\"sobrevivencia\",\"vagas\":[{\"nome\":\"Um\",\"bot\":null,\"avatar\":{},\"idUsuario\":99}],\"checkpoint\":\"privado\"}";
        String quadro="{\"k\":\"quadro\",\"n\":3,\"s\":{\"jogadores\":[{\"id\":0,\"idUsuario\":99}],\"bombas\":[],\"escondidos\":{\"__m\":[[1,\"fogo\"]]},\"semente\":111},\"m\":{\"fase\":\"jogando\",\"mao\":\"privada\"},\"ev\":[]}";
        service.receber(tela,prefixo+partida+"}");
        assertFalse(ultima(espectador).path("d").path("vagas").get(0).has("idUsuario"));
        assertFalse(ultima(espectador).path("d").has("checkpoint"));
        service.receber(tela,prefixo+quadro+"}");
        JsonNode publico=ultima(espectador).path("d");assertEquals(3,publico.path("n").asInt());
        assertFalse(publico.path("s").has("semente"));assertEquals(0,publico.path("s").path("escondidos").path("__m").size());
        assertFalse(publico.path("s").path("jogadores").get(0).has("idUsuario"));
        assertFalse(publico.path("m").has("mao"));
        Canal novo=conectar(como(2,()->service.entrar(sala.getCodigo(),true)),"novo-espectador");
        long novaConexao=ultima(tela).path("espectadoresVagas").get(0).path("conexao").asLong();
        assertEquals(conexao+1,novaConexao);
        int semMetadados=novo.recebidas.size();
        service.receber(tela,prefixo+partida+"}");service.receber(tela,prefixo+quadro+"}");
        assertEquals(semMetadados,novo.recebidas.size());
        String novaPrefixo=prefixo.replace("\"destinoConexao\":"+conexao,"\"destinoConexao\":"+novaConexao);
        service.receber(tela,novaPrefixo+quadro+"}");
        assertEquals(semMetadados,novo.recebidas.size());
        service.receber(tela,novaPrefixo+partida+"}");service.receber(tela,novaPrefixo+quadro+"}");
        assertEquals(semMetadados+2,novo.recebidas.size());
        service.receber(tela,"{\"t\":\"fase\",\"emPartida\":false}");
        assertEquals(0,ultima(tela).path("espectadoresVagas").size());
        assertTrue(novo.recebidas.stream().anyMatch(v->v.contains("\"espectador\":false")));
    }
}
