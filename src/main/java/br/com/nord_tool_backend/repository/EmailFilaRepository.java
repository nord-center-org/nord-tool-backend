package br.com.nord_tool_backend.repository;

import java.time.LocalDateTime;
import java.util.List;

/** SPEC-38 E01: a fila de envio de e-mail ({@code email_envio}). */
public interface EmailFilaRepository {

    /** Entra na transação de quem chama: se ela desfaz, o e-mail não sai. */
    void enfileirar(String para, String modelo, String parametrosCifrados, LocalDateTime agora);

    /** Pega até {@code limite} pendentes vencidos, conta a tentativa e os segura até {@code reservaAte}. */
    List<Envio> reservar(LocalDateTime agora, LocalDateTime reservaAte, int limite);

    void marcarEnviado(Long id, LocalDateTime agora);

    void reagendar(Long id, LocalDateTime proxima, String erro);

    void marcarFalhou(Long id, LocalDateTime agora, String erro);

    long pendentes();

    record Envio(Long id, String para, String modelo, String parametros, int tentativas) {
    }
}
