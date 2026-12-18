package br.com.nord_tool_backend.support;

import br.com.nord_tool_backend.service.GameSalaService;
import br.com.nord_tool_backend.websocket.CanalSala;
import br.com.nord_tool_backend.websocket.GameSalaWebSocketHandler;
import org.apache.tomcat.websocket.server.WsSci;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.server.servlet.context.AnnotationConfigServletWebServerApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

class GameSalaWebSocketTomcatTest {

    @Test
    void trocaMensagensEmOrdemPeloWebSocketRealDoTomcat() throws Exception {
        try (AnnotationConfigServletWebServerApplicationContext app =
                     new AnnotationConfigServletWebServerApplicationContext(Config.class)) {
            BlockingQueue<String> mensagens = new LinkedBlockingQueue<>();
            CompletableFuture<Integer> codigoFechamento = new CompletableFuture<>();
            String url = "ws://127.0.0.1:" + app.getWebServer().getPort() + "/api/v1/nord-tool/games/ws?bilhete=qa";
            WebSocket cliente = HttpClient.newHttpClient().newWebSocketBuilder().connectTimeout(Duration.ofSeconds(3))
                    .buildAsync(URI.create(url), new WebSocket.Listener() {
                        private final StringBuilder texto = new StringBuilder();

                        @Override
                        public CompletionStage<?> onText(WebSocket ws, CharSequence dados, boolean ultimo) {
                            texto.append(dados);
                            if (ultimo) {
                                mensagens.add(texto.toString());
                                texto.setLength(0);
                            }
                            ws.request(1);
                            return null;
                        }

                        @Override
                        public CompletionStage<?> onClose(WebSocket ws, int status, String razao) {
                            codigoFechamento.complete(status);
                            return null;
                        }
                    }).get(5, TimeUnit.SECONDS);
            try {
                assertEquals("conectado", mensagens.poll(3, TimeUnit.SECONDS));
                cliente.sendText("snes-pulso", true).get(3, TimeUnit.SECONDS);
                for (int i = 0; i < 10; i++) assertEquals("quadro-" + i, mensagens.poll(3, TimeUnit.SECONDS));
                assertEquals(1008, codigoFechamento.get(3, TimeUnit.SECONDS));
            } finally {
                cliente.abort();
            }
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableWebMvc
    @EnableWebSocket
    static class Config {

        @Bean
        TomcatServletWebServerFactory fabrica() {
            TomcatServletWebServerFactory fabrica = new TomcatServletWebServerFactory(0);
            fabrica.setAddress(java.net.InetAddress.getLoopbackAddress());
            fabrica.addContextCustomizers(ctx -> ctx.addServletContainerInitializer(new WsSci(), java.util.Set.of()));
            return fabrica;
        }

        @Bean
        ServletRegistrationBean<DispatcherServlet> dispatcher(WebApplicationContext app) {
            return new ServletRegistrationBean<>(new DispatcherServlet(app), "/");
        }

        @Bean
        GameSalaService salas() {
            GameSalaService salas = mock(GameSalaService.class);
            doAnswer(m -> {
                m.getArgument(1, CanalSala.class).enviar("conectado");
                return null;
            }).when(salas).conectar(anyString(), any(CanalSala.class));
            doAnswer(m -> {
                CanalSala canal = m.getArgument(0, CanalSala.class);
                for (int i = 0; i < 10; i++) canal.enviar("quadro-" + i);
                canal.fechar("fim");
                return null;
            }).when(salas).receber(any(CanalSala.class), anyString());
            return salas;
        }

        @Bean
        WebSocketConfigurer websocket(GameSalaService salas) {
            return registro -> registro.addHandler(new GameSalaWebSocketHandler(salas), "/api/v1/nord-tool/games/ws");
        }
    }
}