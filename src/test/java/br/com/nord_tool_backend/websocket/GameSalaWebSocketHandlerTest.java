package br.com.nord_tool_backend.websocket;

import br.com.nord_tool_backend.service.GameSalaService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.adapter.NativeWebSocketSession;

import javax.websocket.RemoteEndpoint;
import javax.websocket.SendHandler;
import javax.websocket.SendResult;
import javax.websocket.Session;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GameSalaWebSocketHandlerTest {

    @Test
    void conexaoComEnvioPendenteNaoAtrasaOutroJogadorEOrdemEConservada() throws Exception {
        GameSalaService salas = mock(GameSalaService.class);
        GameSalaWebSocketHandler handler = new GameSalaWebSocketHandler(salas);
        Cliente lento = new Cliente("lento");
        Cliente rapido = new Cliente("rapido");
        CanalSala a = conectar(salas, handler, lento);
        CanalSala b = conectar(salas, handler, rapido);

        a.enviar("1");
        a.enviar("2");
        b.enviar("1");
        rapido.confirmar(0);

        assertEquals(List.of("1"), lento.mensagens);
        assertEquals(List.of("1"), rapido.mensagens);
        verify(lento.sessao, never()).sendMessage(any());

        a.fechar("fim");
        verify(lento.sessao, never()).close(any(CloseStatus.class));
        lento.confirmar(0);
        assertEquals(List.of("1", "2"), lento.mensagens);
        verify(lento.sessao, never()).close(any(CloseStatus.class));
        lento.confirmar(1);
        verify(lento.sessao, timeout(TimeUnit.SECONDS.toMillis(2)))
                .close(CloseStatus.POLICY_VIOLATION.withReason("fim"));
    }

    @Test
    void lotarFilaFechaSomenteConexaoLentaSemReenviarQuadrosVelhos() throws Exception {
        GameSalaService salas = mock(GameSalaService.class);
        GameSalaWebSocketHandler handler = new GameSalaWebSocketHandler(salas);
        Cliente lento = new Cliente("lento");
        Cliente rapido = new Cliente("rapido");
        CanalSala a = conectar(salas, handler, lento);
        CanalSala b = conectar(salas, handler, rapido);
        for (int i = 0; i < 66; i++) a.enviar("quadro " + i);
        b.enviar("continua");

        verify(lento.sessao, timeout(TimeUnit.SECONDS.toMillis(2)))
                .close(CloseStatus.POLICY_VIOLATION.withReason("Conexão da sala muito lenta"));
        lento.confirmar(0);
        assertEquals(List.of("quadro 0"), lento.mensagens);
        assertEquals(List.of("continua"), rapido.mensagens);
        verify(rapido.sessao, never()).close(any(CloseStatus.class));
    }

    @Test
    void retornoSincronoDrenaEmOrdemEUsaBytesUtf8ParaOLimite() {
        List<String> mensagens = new ArrayList<>();
        List<String> motivos = new ArrayList<>();
        FilaEnvioSala fila = new FilaEnvioSala(8, 3, (texto, retorno) -> {
            mensagens.add(texto);
            retorno.accept(true);
        }, motivos::add);
        fila.adicionar("rápido");
        fila.adicionar("éééé");
        fila.adicionar("ééééé");
        assertEquals(List.of("rápido", "éééé"), mensagens);
        assertEquals(List.of("Conexão da sala muito lenta"), motivos);
    }

    @Test
    void erroDeEnvioLimpaPendenciasEDesconexaoNaoRepeteEncerramento() {
        List<Consumer<Boolean>> callbacks = new ArrayList<>();
        List<String> motivos = new ArrayList<>();
        FilaEnvioSala fila = new FilaEnvioSala(16, 3, (texto, retorno) -> callbacks.add(retorno), motivos::add);
        fila.adicionar("1");
        fila.adicionar("2");
        callbacks.get(0).accept(false);
        fila.descartar();
        fila.fecharDepoisDosEnvios("outra razão");
        assertEquals(1, callbacks.size());
        assertEquals(1, motivos.size());
        assertTrue(motivos.get(0).contains("lenta"));
    }

    @Test
    void fallbackMantemEnvioParaSessaoSemEndpointNativo() throws Exception {
        GameSalaService salas = mock(GameSalaService.class);
        GameSalaWebSocketHandler handler = new GameSalaWebSocketHandler(salas);
        WebSocketSession sessao = mock(WebSocketSession.class);
        when(sessao.getId()).thenReturn("compat");
        when(sessao.getUri()).thenReturn(URI.create("ws://localhost/ws/games?bilhete=compat"));
        when(sessao.isOpen()).thenReturn(true);
        handler.afterConnectionEstablished(sessao);
        ArgumentCaptor<CanalSala> canal = ArgumentCaptor.forClass(CanalSala.class);
        verify(salas).conectar(eq("compat"), canal.capture());
        canal.getValue().enviar("compatível");
        ArgumentCaptor<TextMessage> texto = ArgumentCaptor.forClass(TextMessage.class);
        verify(sessao).sendMessage(texto.capture());
        assertEquals("compatível", texto.getValue().getPayload());
        canal.getValue().fechar("fim");
        verify(sessao).close(CloseStatus.POLICY_VIOLATION.withReason("fim"));
    }

    private static CanalSala conectar(GameSalaService salas, GameSalaWebSocketHandler handler, Cliente cliente) {
        handler.afterConnectionEstablished(cliente.sessao);
        ArgumentCaptor<CanalSala> captor = ArgumentCaptor.forClass(CanalSala.class);
        verify(salas).conectar(eq(cliente.sessao.getId()), captor.capture());
        return captor.getValue();
    }

    private static final class Cliente {
        private final NativeWebSocketSession sessao = mock(NativeWebSocketSession.class);
        private final List<String> mensagens = new ArrayList<>();
        private final List<SendHandler> callbacks = new ArrayList<>();

        private Cliente(String id) {
            Session nativa = mock(Session.class);
            RemoteEndpoint.Async remoto = mock(RemoteEndpoint.Async.class);
            when(sessao.getId()).thenReturn(id);
            when(sessao.getUri()).thenReturn(URI.create("ws://localhost/ws/games?bilhete=" + id));
            when(sessao.isOpen()).thenReturn(true);
            when(sessao.getNativeSession(Session.class)).thenReturn(nativa);
            when(nativa.getAsyncRemote()).thenReturn(remoto);
            doAnswer(chamada -> {
                mensagens.add(chamada.getArgument(0));
                callbacks.add(chamada.getArgument(1));
                return null;
            }).when(remoto).sendText(any(String.class), any(SendHandler.class));
        }

        private void confirmar(int i) { callbacks.get(i).onResult(new SendResult()); }
    }
}