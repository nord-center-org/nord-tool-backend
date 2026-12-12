package br.com.nord_tool_backend.websocket;

import br.com.nord_tool_backend.service.GameSalaService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.adapter.NativeWebSocketSession;
import org.springframework.web.util.UriComponentsBuilder;

import javax.websocket.RemoteEndpoint;
import javax.websocket.Session;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ForkJoinPool;

/**
 * WebSocket das salas de Games. Só traduz a conexão em {@link CanalSala}: a regra (bilhete, vagas, repasse) fica no
 * {@link GameSalaService}. O bilhete vem na query ({@code ?bilhete=}), porque o navegador não manda cabeçalho no WebSocket.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GameSalaWebSocketHandler extends TextWebSocketHandler {

    private static final int LIMITE_ENVIO_MS = 5_000;
    private static final int LIMITE_BUFFER = 256 * 1024;
    private static final int MAX_MOTIVO = 100;
    private static final int LIMITE_MENSAGENS = 64;
    private static final long LIMITE_ENVIO_ASYNC_MS = 1500;

    private static final ForkJoinPool FECHAMENTOS = new ForkJoinPool(2);

    private final GameSalaService salas;
    private final Map<String, CanalSala> canais = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        Session nativa = session instanceof NativeWebSocketSession
                ? ((NativeWebSocketSession) session).getNativeSession(Session.class) : null;
        CanalSala canal = nativa == null
                ? new Canal(new ConcurrentWebSocketSessionDecorator(session, LIMITE_ENVIO_MS, LIMITE_BUFFER))
                : new CanalAssincrono(session, nativa);
        canais.put(session.getId(), canal);
        salas.conectar(bilhete(session.getUri()), canal);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        CanalSala canal = canais.get(session.getId());
        if (canal != null) salas.receber(canal, message.getPayload());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        CanalSala canal = canais.remove(session.getId());
        if (canal instanceof CanalAssincrono) ((CanalAssincrono) canal).fila.descartar();
        if (canal != null) salas.desconectar(canal);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.debug("Erro de transporte na sala de games: {}", exception.getMessage());
    }

    private static String bilhete(URI uri) {
        return uri == null ? null : UriComponentsBuilder.fromUri(uri).build().getQueryParams().getFirst("bilhete");
    }

    /** No Tomcat, a sala entrega uma mensagem sem esperar a conexão do jogador escrever. */
    private static final class CanalAssincrono implements CanalSala {
        private final WebSocketSession sessao;
        private final FilaEnvioSala fila;

        private CanalAssincrono(WebSocketSession sessao, Session nativa) {
            this.sessao = sessao;
            RemoteEndpoint.Async envio = nativa.getAsyncRemote();
            envio.setSendTimeout(LIMITE_ENVIO_ASYNC_MS);
            this.fila = new FilaEnvioSala(LIMITE_BUFFER, LIMITE_MENSAGENS,
                    (json, concluir) -> envio.sendText(json, resultado -> concluir.accept(resultado.isOK())),
                    motivo -> FECHAMENTOS.execute(() -> fecharSessao(sessao, motivo)));
        }

        @Override
        public String id() { return sessao.getId(); }

        @Override
        public void enviar(String json) { if (sessao.isOpen()) fila.adicionar(json); }

        @Override
        public void fechar(String motivo) { fila.fecharDepoisDosEnvios(motivo); }
    }

    private static void fecharSessao(WebSocketSession sessao, String motivo) {
        if (!sessao.isOpen()) return;
        // O protocolo WebSocket limita o motivo por bytes UTF-8.
        int fim = motivo.length();
        while (fim > 0 && motivo.substring(0, fim).getBytes(StandardCharsets.UTF_8).length > MAX_MOTIVO) {
            fim = motivo.offsetByCodePoints(fim, -1);
        }
        try {
            sessao.close(CloseStatus.POLICY_VIOLATION.withReason(motivo.substring(0, fim)));
        } catch (IOException | IllegalStateException e) {
            log.debug("Não deu para fechar a conexão da sala de games: {}", e.getMessage());
        }
    }

    /** A conexão vista pelo serviço. */
    private static final class Canal implements CanalSala {
        private final WebSocketSession sessao;

        private Canal(WebSocketSession sessao) {
            this.sessao = sessao;
        }

        @Override
        public String id() {
            return sessao.getId();
        }

        @Override
        public void enviar(String json) {
            if (!sessao.isOpen()) return;
            try {
                sessao.sendMessage(new TextMessage(json.getBytes(StandardCharsets.UTF_8)));
            } catch (IOException | IllegalStateException e) {
                log.debug("Não deu para enviar para a sala de games: {}", e.getMessage());
            }
        }

        @Override
        public void fechar(String motivo) {
            fecharSessao(sessao, motivo);
        }
    }
}
