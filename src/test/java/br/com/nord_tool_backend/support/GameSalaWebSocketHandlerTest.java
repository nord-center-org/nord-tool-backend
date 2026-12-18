package br.com.nord_tool_backend.support;

import br.com.nord_tool_backend.service.GameSalaService;
import br.com.nord_tool_backend.websocket.CanalSala;
import br.com.nord_tool_backend.websocket.GameSalaWebSocketHandler;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.adapter.NativeWebSocketSession;

import jakarta.websocket.RemoteEndpoint;
import jakarta.websocket.SendHandler;
import jakarta.websocket.SendResult;
import jakarta.websocket.Session;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
    void retornoSincronoDrenaEmOrdemEUsaBytesUtf8ParaOLimite() throws Exception {
        GameSalaService salas = mock(GameSalaService.class);
        GameSalaWebSocketHandler handler = new GameSalaWebSocketHandler(salas);
        Cliente rapido = new Cliente("rapido");
        rapido.confirmarSincrono = true;
        CanalSala canal = conectar(salas, handler, rapido);
        String ateOLimite = "é".repeat(128 * 1024);

        canal.enviar("rápido");
        canal.enviar(ateOLimite);
        canal.enviar(ateOLimite + "é");

        assertEquals(List.of("rápido", ateOLimite), rapido.mensagens);
        verify(rapido.sessao, timeout(TimeUnit.SECONDS.toMillis(2)))
                .close(CloseStatus.POLICY_VIOLATION.withReason("Conexão da sala muito lenta"));
    }

    @Test
    void erroDeEnvioLimpaPendenciasEDesconexaoNaoRepeteEncerramento() throws Exception {
        GameSalaService salas = mock(GameSalaService.class);
        GameSalaWebSocketHandler handler = new GameSalaWebSocketHandler(salas);
        Cliente lento = new Cliente("lento");
        CanalSala canal = conectar(salas, handler, lento);
        canal.enviar("1");
        canal.enviar("2");
        lento.callbacks.get(0).onResult(new SendResult(new IOException("QA")));
        verify(lento.sessao, timeout(TimeUnit.SECONDS.toMillis(2)))
                .close(CloseStatus.POLICY_VIOLATION.withReason("Conexão da sala muito lenta"));
        handler.afterConnectionClosed(lento.sessao, CloseStatus.NORMAL);
        canal.fechar("outra razão");

        assertEquals(List.of("1"), lento.mensagens);
        verify(salas).desconectar(canal);
        verify(lento.sessao, never()).close(CloseStatus.POLICY_VIOLATION.withReason("outra razão"));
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
        private boolean confirmarSincrono;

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
                SendHandler retorno = chamada.getArgument(1);
                callbacks.add(retorno);
                if (confirmarSincrono) retorno.onResult(new SendResult());
                return null;
            }).when(remoto).sendText(any(String.class), any(SendHandler.class));
        }

        private void confirmar(int i) { callbacks.get(i).onResult(new SendResult()); }
    }
}