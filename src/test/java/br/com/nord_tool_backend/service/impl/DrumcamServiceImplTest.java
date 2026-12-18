package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.Usuario;
import br.com.nord_tool_backend.dto.DrumcamAcessoCameraDto;
import br.com.nord_tool_backend.dto.DrumcamBilheteDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.repository.UsuarioRepository;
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
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DrumcamServiceImplTest {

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
    private DrumcamServiceImpl service;
    private long usuarioAtual = 1L;
    private AutorizacaoService autorizacao;
    private UsuarioRepository usuarios;
    private static final String JPEG = "/9j/AA==";

    @BeforeEach
    void setUp() {
        autorizacao = mock(AutorizacaoService.class);
        usuarios = mock(UsuarioRepository.class);
        when(autorizacao.exigir(Modulo.REPERTORIO, Acao.LEITURA)).thenAnswer(i -> new UsuarioAutenticado(usuarioAtual, "u@obra.com", "USUARIO",
            Collections.emptyMap(), 0, Instant.now()));
        when(autorizacao.exigir(Modulo.REPERTORIO, Acao.ESCRITA)).thenAnswer(i -> new UsuarioAutenticado(usuarioAtual, "u@obra.com", "USUARIO",
            Collections.emptyMap(), 0, Instant.now()));
        relogio = new Relogio();
        service = new DrumcamServiceImpl(autorizacao, usuarios, mapper, relogio, new SecureRandom(), DrumcamServiceImpl.chave("", "segredo-jwt-de-teste"));
    }

    private Canal conectar(long usuario, String papel, String nome, String id) {
        usuarioAtual = usuario;
        DrumcamBilheteDto b = service.bilhete(papel, nome);
        Canal c = new Canal(id);
        service.conectar(b.getBilhete(), c);
        return c;
    }

    private JsonNode ultima(Canal c) throws Exception {
        return mapper.readTree(c.recebidas.get(c.recebidas.size() - 1));
    }

    private Canal cameraTemporaria() {
        Canal camera = conectar(1L, "camera", "Palco", "cam1");
        service.receber(camera, "{\"t\":\"info\",\"tipo\":\"aovivo\",\"previaTemporaria\":true}");
        return camera;
    }

    private Usuario destinatario(long id, boolean ativo) {
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setInAtivo(ativo);
        usuario.setNmNome("Músico");
        return usuario;
    }

    private DrumcamAcessoCameraDto liberar() {
        usuarioAtual = 1L;
        when(usuarios.buscarPorEmail("musico@obra.com")).thenReturn(Optional.of(destinatario(2L, true)));
        return service.liberarCamera("cam1", "musico@obra.com", 15, false);
    }

    @Test
    void previaLimitadaACameraDestinatarioEPrazoSemAcessoAosControles() throws Exception {
        Canal camera = cameraTemporaria();
        DrumcamAcessoCameraDto convite = liberar();
        assertTrue(convite.isEnviado());
        assertEquals("Músico", convite.getConta());
        assertEquals("Palco", convite.getNomeCamera());
        assertEquals(relogio.instant().plusSeconds(900), convite.getExpiraEm());

        Canal estranho = conectar(3L, "controle", "Painel", "c3");
        assertEquals(0, ultima(estranho).path("lista").size());
        assertTrue(service.listarAcessos().isEmpty());
        assertThrows(NaoEncontradoException.class, () -> service.previaCompartilhada(convite.getId()));
        assertThrows(NaoEncontradoException.class, () -> service.revogarAcessoCamera(convite.getId()));

        Canal convidado = conectar(2L, "controle", "Painel", "c2");
        assertEquals(0, ultima(convidado).path("lista").size());
        DrumcamAcessoCameraDto recebido = service.listarAcessos().get(0);
        assertFalse(recebido.isEnviado());
        assertEquals("", recebido.getConta());
        assertEquals("", service.previaCompartilhada(convite.getId()).getJpeg());
        assertEquals("pedido-previa-camera", ultima(camera).path("t").asString());
        assertTrue(ultima(camera).path("ativo").asBoolean());

        int mensagens = camera.recebidas.size();
        service.receber(convidado, "{\"t\":\"sinal\",\"camera\":\"cam1\",\"dados\":{\"tipo\":\"ver\"}}");
        service.receber(convidado, "{\"t\":\"req\",\"camera\":\"cam1\",\"id\":\"1\",\"c\":\"/api/gravar\"}");
        assertEquals(mensagens, camera.recebidas.size());
        assertEquals(503, ultima(convidado).path("s").asInt());

        service.receber(camera, "{\"t\":\"previa-camera\",\"jpeg\":\"/9j/<html>\"}");
        assertEquals("", service.previaCompartilhada(convite.getId()).getJpeg());
        service.receber(camera, "{\"t\":\"previa-camera\",\"jpeg\":\"" + JPEG + "\"}");
        assertEquals(JPEG, service.previaCompartilhada(convite.getId()).getJpeg());

        relogio.andar(Duration.ofMinutes(15));
        assertThrows(NaoEncontradoException.class, () -> service.previaCompartilhada(convite.getId()));
        assertTrue(service.listarAcessos().isEmpty());
        assertFalse(ultima(camera).path("ativo").asBoolean());
    }

    @Test
    void revokeBloqueiaNovosQuadrosMesmoAposIniciarEConviteNaoSobreviveARedesconexao() throws Exception {
        Canal camera = cameraTemporaria();
        DrumcamAcessoCameraDto convite = liberar();
        usuarioAtual = 2L;
        service.previaCompartilhada(convite.getId());
        service.receber(camera, "{\"t\":\"previa-camera\",\"jpeg\":\"" + JPEG + "\"}");
        usuarioAtual = 1L;
        service.revogarAcessoCamera(convite.getId());
        assertFalse(ultima(camera).path("ativo").asBoolean());
        usuarioAtual = 2L;
        service.receber(camera, "{\"t\":\"previa-camera\",\"jpeg\":\"" + JPEG + "\"}");
        assertThrows(NaoEncontradoException.class, () -> service.previaCompartilhada(convite.getId()));

        DrumcamAcessoCameraDto anterior = liberar();
        DrumcamAcessoCameraDto novo = liberar();
        assertNotEquals(anterior.getId(), novo.getId());
        usuarioAtual = 2L;
        assertThrows(NaoEncontradoException.class, () -> service.previaCompartilhada(anterior.getId()));
        service.desconectar(camera);
        cameraTemporaria();
        usuarioAtual = 2L;
        assertThrows(NaoEncontradoException.class, () -> service.previaCompartilhada(novo.getId()));
    }

    @Test
    void exigeAcessoAoModuloDonoDaCameraContaAtivaEPrazoPermitido() {
        cameraTemporaria();
        assertThrows(EntradaInvalidaException.class, () -> service.liberarCamera("cam1", "musico@obra.com", 1, false));
        assertThrows(EntradaInvalidaException.class, () -> service.liberarCamera("cam1", "", 15, false));
        assertThrows(NaoEncontradoException.class, () -> service.liberarCamera("cam1", "desconhecido@obra.com", 15, false));
        when(usuarios.buscarPorEmail("musico@obra.com")).thenReturn(Optional.of(destinatario(2L, false)));
        assertThrows(NaoEncontradoException.class, () -> service.liberarCamera("cam1", "musico@obra.com", 15, false));
        usuarioAtual = 3L;
        assertThrows(NaoEncontradoException.class, () -> service.liberarCamera("cam1", "musico@obra.com", 15, false));
        when(autorizacao.exigir(Modulo.REPERTORIO, Acao.ESCRITA)).thenThrow(new AcessoNegadoException("Sem acesso"));
        assertThrows(AcessoNegadoException.class, this::liberar);
        when(autorizacao.exigir(Modulo.REPERTORIO, Acao.LEITURA)).thenThrow(new AcessoNegadoException("Sem acesso"));
        assertThrows(AcessoNegadoException.class, service::listarAcessos);
    }

    @Test
    void todosComLeituraVeemSoAPreviaAteODonoRevogar() throws Exception {
        Canal camera = cameraTemporaria();
        Canal leitor = conectar(2L, "controle", null, "leitor");
        assertTrue(service.listarAcessos().isEmpty());
        assertThrows(NaoEncontradoException.class, () -> service.liberarCamera("cam1", null, 15, true));

        usuarioAtual = 1L;
        assertThrows(EntradaInvalidaException.class, () -> service.liberarCamera("cam1", "teste@example.test", 15, true));
        assertThrows(EntradaInvalidaException.class, () -> service.liberarCamera("cam1", null, 15, false));
        DrumcamAcessoCameraDto aberto = service.liberarCamera("cam1", null, 15, true);
        assertTrue(aberto.isTodos());
        assertTrue(aberto.isEnviado());
        assertThrows(NaoEncontradoException.class, () -> service.previaCompartilhada(aberto.getId()));

        usuarioAtual = 2L;
        DrumcamAcessoCameraDto recebido = service.listarAcessos().get(0);
        assertTrue(recebido.isTodos());
        assertFalse(recebido.isEnviado());
        assertEquals("", service.previaCompartilhada(aberto.getId()).getJpeg());
        assertTrue(ultima(camera).path("ativo").asBoolean());
        int mensagens = camera.recebidas.size();
        service.receber(leitor, "{\"t\":\"sinal\",\"camera\":\"cam1\",\"dados\":{\"tipo\":\"quero\"}}");
        service.receber(leitor, "{\"t\":\"req\",\"camera\":\"cam1\",\"id\":1,\"m\":\"POST\",\"c\":\"gravar\"}");
        assertEquals(mensagens, camera.recebidas.size());
        assertEquals(503, ultima(leitor).path("s").asInt());
        assertThrows(NaoEncontradoException.class, () -> service.revogarAcessoCamera(aberto.getId()));
        service.receber(camera, "{\"t\":\"previa-camera\",\"jpeg\":\"" + JPEG + "\"}");
        assertEquals(JPEG, service.previaCompartilhada(aberto.getId()).getJpeg());

        usuarioAtual = 3L;
        assertEquals(JPEG, service.previaCompartilhada(aberto.getId()).getJpeg());
        usuarioAtual = 1L;
        service.revogarAcessoCamera(aberto.getId());
        assertFalse(ultima(camera).path("ativo").asBoolean());
        usuarioAtual = 2L;
        assertTrue(service.listarAcessos().isEmpty());
        assertThrows(NaoEncontradoException.class, () -> service.previaCompartilhada(aberto.getId()));
        when(autorizacao.exigir(Modulo.REPERTORIO, Acao.LEITURA)).thenThrow(new AcessoNegadoException("Sem acesso"));
        assertThrows(AcessoNegadoException.class, () -> service.previaCompartilhada(aberto.getId()));
    }

    @Test
    void conviteIndividualPermaneceSeparadoDaLiberacaoParaTodos() {
        Canal camera = cameraTemporaria();
        DrumcamAcessoCameraDto individual = liberar();
        DrumcamAcessoCameraDto geral = service.liberarCamera("cam1", null, 15, true);
        DrumcamAcessoCameraDto renovado = service.liberarCamera("cam1", null, 15, true);
        assertNotEquals(geral.getId(), renovado.getId());
        assertEquals(2, service.listarAcessos().size());
        usuarioAtual = 3L;
        assertEquals(1, service.listarAcessos().size());
        assertThrows(NaoEncontradoException.class, () -> service.previaCompartilhada(geral.getId()));
        assertThrows(NaoEncontradoException.class, () -> service.previaCompartilhada(individual.getId()));
        usuarioAtual = 1L;
        service.revogarAcessoCamera(renovado.getId());
        usuarioAtual = 2L;
        assertEquals(individual.getId(), service.listarAcessos().get(0).getId());
        assertEquals("", service.previaCompartilhada(individual.getId()).getJpeg());
        usuarioAtual = 1L;
        DrumcamAcessoCameraDto expira = service.liberarCamera("cam1", null, 15, true);
        relogio.andar(Duration.ofMinutes(15));
        usuarioAtual = 3L;
        assertThrows(NaoEncontradoException.class, () -> service.previaCompartilhada(expira.getId()));
        assertTrue(service.listarAcessos().isEmpty());
        service.desconectar(camera);
    }

    @Test
    void bilheteDeUsoUnicoEPapelValido() {
        DrumcamBilheteDto b = service.bilhete("camera", "Igreja");
        assertEquals("camera", b.getPapel());
        assertNotNull(b.getBilhete());
        Canal um = new Canal("a");
        service.conectar(b.getBilhete(), um);
        assertNull(um.fechadoPor);
        Canal dois = new Canal("b");
        service.conectar(b.getBilhete(), dois);
        assertNotNull(dois.fechadoPor, "o bilhete não serve duas vezes");
        Canal tres = new Canal("c");
        service.conectar(null, tres);
        assertNotNull(tres.fechadoPor);
        assertThrows(EntradaInvalidaException.class, () -> service.bilhete("tela", null));
    }

    @Test
    void bilheteVencidoFechaEALimpezaDescarta() {
        DrumcamBilheteDto b = service.bilhete("controle", null);
        relogio.andar(Duration.ofSeconds(61));
        Canal c = new Canal("x");
        service.conectar(b.getBilhete(), c);
        assertNotNull(c.fechadoPor);
        DrumcamBilheteDto outro = service.bilhete("controle", null);
        relogio.andar(Duration.ofSeconds(61));
        service.limpar();
        Canal d = new Canal("y");
        service.conectar(outro.getBilhete(), d);
        assertNotNull(d.fechadoPor);
    }

    @Test
    void controleVeAsCamerasDaPessoaEAListaAtualiza() throws Exception {
        Canal controle = conectar(1, "controle", null, "ctl");
        JsonNode lista = ultima(controle);
        assertEquals("cameras", lista.path("t").asString());
        assertEquals(0, lista.path("lista").size());
        Canal camera = conectar(1, "camera", "Igreja <b>\u0001", "cam");
        assertEquals("ok", mapper.readTree(camera.recebidas.get(0)).path("t").asString());
        lista = ultima(controle);
        assertEquals(1, lista.path("lista").size());
        assertEquals("cam", lista.path("lista").get(0).path("id").asString());
        assertEquals("Igreja b", lista.path("lista").get(0).path("nome").asString());
        // A câmera de outra pessoa não aparece.
        conectar(2, "camera", "", "cam2");
        assertEquals(1, ultima(controle).path("lista").size());
        service.desconectar(camera);
        assertEquals(0, ultima(controle).path("lista").size());
    }

    @Test
    void repassaPedidoERespostaSoEntreAMesmaPessoa() throws Exception {
        Canal camera = conectar(1, "camera", "Igreja", "cam");
        Canal controle = conectar(1, "controle", null, "ctl");
        Canal intruso = conectar(2, "controle", null, "ctl2");
        service.receber(controle, "{\"t\":\"req\",\"camera\":\"cam\",\"id\":7,\"m\":\"GET\",\"c\":\"estado\"}");
        JsonNode pedido = ultima(camera);
        assertEquals("req", pedido.path("t").asString());
        assertEquals("ctl", pedido.path("de").asString());
        assertEquals("estado", pedido.path("c").asString());
        assertTrue(pedido.path("camera").isMissingNode());
        service.receber(camera, "{\"t\":\"resp\",\"para\":\"ctl\",\"id\":7,\"s\":200,\"b\":\"e30=\"}");
        JsonNode resposta = ultima(controle);
        assertEquals(200, resposta.path("s").asInt());
        assertEquals("cam", resposta.path("camera").asString());
        assertTrue(resposta.path("para").isMissingNode());
        // O controle de outra pessoa não alcança a câmera, e a câmera não responde para ele.
        int antes = camera.recebidas.size();
        service.receber(intruso, "{\"t\":\"req\",\"camera\":\"cam\",\"id\":1,\"m\":\"POST\",\"c\":\"gravar\"}");
        assertEquals(antes, camera.recebidas.size());
        assertEquals(503, ultima(intruso).path("s").asInt());
        int doIntruso = intruso.recebidas.size();
        service.receber(camera, "{\"t\":\"resp\",\"para\":\"ctl2\",\"id\":1,\"s\":200}");
        assertEquals(doIntruso, intruso.recebidas.size());
    }

    @Test
    void ignoraLixoPapelErradoEDesconhecidos() {
        Canal camera = conectar(1, "camera", "Igreja", "cam");
        Canal controle = conectar(1, "controle", null, "ctl");
        int c = camera.recebidas.size(), k = controle.recebidas.size();
        service.receber(controle, "não é json");
        service.receber(controle, "[1,2]");
        service.receber(controle, "{\"t\":\"ping\"}");
        service.receber(camera, "{\"t\":\"req\",\"camera\":\"cam\",\"id\":1}");
        service.receber(controle, "{\"t\":\"resp\",\"para\":\"cam\"}");
        service.receber(new Canal("fantasma"), "{\"t\":\"req\"}");
        service.receber(camera, "{\"t\":\"resp\",\"para\":\"ninguem\",\"id\":1}");
        assertEquals(c, camera.recebidas.size());
        assertEquals(k, controle.recebidas.size());
        service.desconectar(new Canal("fantasma"));
        service.desconectar(controle);
    }

    @Test
    void mensagemGrandeFechaELimitePorSegundo() {
        Canal camera = conectar(1, "camera", "Igreja", "cam");
        Canal controle = conectar(1, "controle", null, "ctl");
        int antes = camera.recebidas.size();
        for (int i = 0; i < DrumcamServiceImpl.MAX_POR_SEGUNDO + 20; i++) {
            service.receber(controle, "{\"t\":\"req\",\"camera\":\"cam\",\"id\":" + i + "}");
        }
        assertEquals(antes + DrumcamServiceImpl.MAX_POR_SEGUNDO, camera.recebidas.size());
        relogio.andar(Duration.ofSeconds(1));
        service.receber(controle, "{\"t\":\"req\",\"camera\":\"cam\",\"id\":999}");
        assertEquals(antes + DrumcamServiceImpl.MAX_POR_SEGUNDO + 1, camera.recebidas.size());
        StringBuilder grande = new StringBuilder();
        while (grande.length() <= DrumcamServiceImpl.MAX_MENSAGEM) grande.append("xxxxxxxxxx");
        service.receber(controle, grande.toString());
        assertNotNull(controle.fechadoPor);
        service.receber(camera, null);
        assertNotNull(camera.fechadoPor);
    }

    @Test
    void limiteDeCamerasEControlesPorPessoaEDeBilhetes() {
        for (int i = 0; i < DrumcamServiceImpl.MAX_CAMERAS_POR_PESSOA; i++) assertNull(conectar(1, "camera", "C" + i, "c" + i).fechadoPor);
        assertNotNull(conectar(1, "camera", "Mais uma", "c-extra").fechadoPor);
        for (int i = 0; i < DrumcamServiceImpl.MAX_CONTROLES_POR_PESSOA; i++) assertNull(conectar(1, "controle", null, "k" + i).fechadoPor);
        assertNotNull(conectar(1, "controle", null, "k-extra").fechadoPor);
        for (int i = 0; i < DrumcamServiceImpl.MAX_BILHETES; i++) service.bilhete("controle", "x".repeat(80));
        assertThrows(EntradaInvalidaException.class, () -> service.bilhete("controle", null));
    }

    @Test
    void sinalDoWebrtcSoEntreAMesmaPessoa() throws Exception {
        Canal camera = conectar(1, "camera", "Palco", "cam");
        Canal controle = conectar(1, "controle", null, "ctl");
        Canal outro = conectar(1, "controle", null, "ctl-b");
        Canal intruso = conectar(2, "controle", null, "ctl2");
        // Controle → câmera.
        service.receber(controle, "{\"t\":\"sinal\",\"camera\":\"cam\",\"dados\":{\"tipo\":\"quero\"}}");
        JsonNode recebido = ultima(camera);
        assertEquals("sinal", recebido.path("t").asString());
        assertEquals("ctl", recebido.path("de").asString());
        assertEquals("quero", recebido.path("dados").path("tipo").asString());
        assertTrue(recebido.path("camera").isMissingNode());
        // Câmera → um controle.
        int doOutro = outro.recebidas.size();
        service.receber(camera, "{\"t\":\"sinal\",\"para\":\"ctl\",\"dados\":{\"tipo\":\"oferta\",\"sdp\":\"v=0\"}}");
        JsonNode oferta = ultima(controle);
        assertEquals("cam", oferta.path("camera").asString());
        assertEquals("oferta", oferta.path("dados").path("tipo").asString());
        assertTrue(oferta.path("para").isMissingNode());
        assertEquals(doOutro, outro.recebidas.size());
        // Câmera → todos os controles da pessoa ("*"), nunca o de outra pessoa.
        int doIntruso = intruso.recebidas.size();
        service.receber(camera, "{\"t\":\"sinal\",\"para\":\"*\",\"dados\":{\"tipo\":\"movimento\"}}");
        assertEquals("movimento", ultima(controle).path("dados").path("tipo").asString());
        assertEquals("movimento", ultima(outro).path("dados").path("tipo").asString());
        assertEquals(doIntruso, intruso.recebidas.size());
        // O intruso não alcança a câmera; câmera sumida não quebra.
        int daCamera = camera.recebidas.size();
        service.receber(intruso, "{\"t\":\"sinal\",\"camera\":\"cam\",\"dados\":{}}");
        service.receber(controle, "{\"t\":\"sinal\",\"camera\":\"sumiu\",\"dados\":{}}");
        assertEquals(daCamera, camera.recebidas.size());
        // Sinal grande demais é ignorado (mas não derruba a conexão).
        StringBuilder grande = new StringBuilder("{\"t\":\"sinal\",\"camera\":\"cam\",\"dados\":\"");
        while (grande.length() <= DrumcamServiceImpl.MAX_SINAL) grande.append("xxxxxxxxxx");
        grande.append("\"}");
        service.receber(controle, grande.toString());
        assertEquals(daCamera, camera.recebidas.size());
        assertNull(controle.fechadoPor);
    }

    @Test
    void cameraTrocaNomeETipoEAListaAtualiza() throws Exception {
        Canal controle = conectar(1, "controle", null, "ctl");
        Canal camera = conectar(1, "camera", "Celular", "cam");
        assertEquals("app", ultima(controle).path("lista").get(0).path("tipo").asString());
        service.receber(camera, "{\"t\":\"info\",\"nome\":\"Bateria <lado>\",\"tipo\":\"aovivo\"}");
        JsonNode lista = ultima(controle);
        assertEquals("Bateria lado", lista.path("lista").get(0).path("nome").asString());
        assertEquals("aovivo", lista.path("lista").get(0).path("tipo").asString());
        // Tipo desconhecido é ignorado; sem nome, o nome fica.
        service.receber(camera, "{\"t\":\"info\",\"tipo\":\"hacker\"}");
        assertEquals("aovivo", ultima(controle).path("lista").get(0).path("tipo").asString());
        assertEquals("Bateria lado", ultima(controle).path("lista").get(0).path("nome").asString());
        // Controle não manda "info".
        int k = controle.recebidas.size();
        service.receber(controle, "{\"t\":\"info\",\"nome\":\"x\"}");
        assertEquals(k, controle.recebidas.size());
    }

    @Test
    void cameraVoltaDepoisDoDeployComOPasseDeRetomadaSemLogin() throws Exception {
        Canal cam = conectar(5L, "camera", "Bateria", "cam1");
        JsonNode ok = mapper.readTree(cam.recebidas.get(0));
        assertEquals("ok", ok.path("t").asString());
        String passe = ok.path("retomar").asString();
        assertTrue(passe.startsWith("r1.5."), "a câmera recebe o passe de retomada");
        Canal painel = conectar(5L, "controle", null, "painel");
        assertTrue(painel.recebidas.isEmpty() || !mapper.readTree(painel.recebidas.get(0)).has("retomar"), "painel não recebe passe");

        // Deploy: o servidor reinicia (memória vazia) com as mesmas chaves JWT.
        AutorizacaoService semLogin = mock(AutorizacaoService.class);
        DrumcamServiceImpl novo = new DrumcamServiceImpl(semLogin, usuarios, mapper, relogio, new SecureRandom(), DrumcamServiceImpl.chave("", "segredo-jwt-de-teste"));
        Canal volta = new Canal("cam2");
        novo.conectar(passe, volta);
        assertNull(volta.fechadoPor, "o passe reconecta sem bilhete nem login");
        JsonNode ok2 = mapper.readTree(volta.recebidas.get(0));
        assertEquals("camera", ok2.path("papel").asString());
        assertNotEquals(passe, ok2.path("retomar").asString(), "um passe novo a cada conexão");
        // O passe serve de novo (várias quedas) enquanto vale.
        Canal denovo = new Canal("cam3");
        novo.conectar(passe, denovo);
        assertNull(denovo.fechadoPor);

        // Outra chave (outro ambiente), adulterado, malformado ou vencido: recusa.
        DrumcamServiceImpl outraChave = new DrumcamServiceImpl(semLogin, usuarios, mapper, relogio, new SecureRandom(), DrumcamServiceImpl.chave("", "outra"));
        Canal x = new Canal("x");
        outraChave.conectar(passe, x);
        assertNotNull(x.fechadoPor);
        for (String ruim : new String[]{"r1.", "r1.6" + passe.substring(4), passe + "a", "r1.5.1.2.@@@", "r1.a.b", "r1.x.1.n." + passe.substring(passe.lastIndexOf('.') + 1)}) {
            Canal r = new Canal("r");
            novo.conectar(ruim, r);
            assertNotNull(r.fechadoPor, "recusa " + ruim);
        }
        String semNumero = "r1.zz.99999999999999.abc";
        Canal sn = new Canal("sn");
        novo.conectar(semNumero + "." + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[32]), sn);
        assertNotNull(sn.fechadoPor);
        relogio.andar(Duration.ofHours(25));
        Canal vencido = new Canal("v");
        novo.conectar(passe, vencido);
        assertNotNull(vencido.fechadoPor, "o passe vence em 24 horas");
    }

    @Test
    void chaveSemJwtEAleatoria() {
        assertEquals(32, DrumcamServiceImpl.chave(null, null).length);
        assertFalse(java.util.Arrays.equals(DrumcamServiceImpl.chave("", ""), DrumcamServiceImpl.chave("", "")));
        assertTrue(java.util.Arrays.equals(DrumcamServiceImpl.chave("k1:abc", ""), DrumcamServiceImpl.chave("k1:abc", "")));
    }
}
