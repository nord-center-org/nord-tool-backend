package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.security.UsuarioAutenticado;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * v8: entrega em tempo real das conversas com pessoa no chat da Lugia. A tela aberta recebe um aviso na hora (SSE) e,
 * fora dela, o outro lado recebe a notificação no celular (Web Push e caixa do app).
 */
public interface LugiaTempoRealService {

    /** Abre o canal de avisos da pessoa logada (fica aberto até a tela fechar ou o tempo acabar). */
    SseEmitter inscrever();

    /**
     * Chegou uma mensagem numa conversa com pessoa: avisa as telas abertas dos dois lados e manda a notificação para
     * quem recebeu. Nunca lança: falha de entrega não desfaz a mensagem gravada.
     */
    void mensagemNova(Long idConversa, Long idDestino, String deQuem, String trecho, UsuarioAutenticado autor);
}
