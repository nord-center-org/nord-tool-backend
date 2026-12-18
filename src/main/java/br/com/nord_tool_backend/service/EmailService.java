package br.com.nord_tool_backend.service;

/**
 * E-mail em texto simples. {@link #enfileirar} é o caminho normal (SPEC-38): grava na fila, na transação de quem chama,
 * e o {@link EmailFilaService} envia depois. {@link #enviar} manda na hora e só fica para quem precisa do resultado
 * (a senha provisória do administrador, decisão P3).
 */
public interface EmailService {

    /** Devolve true se a mensagem foi entregue ao provedor. Sem envio configurado, só registra no log. */
    boolean enviar(String para, String assunto, String texto);

    /** {@code modelo} identifica o aviso no registro da fila (ex.: CONFIRMACAO_EMAIL); o conteúdo vai cifrado. */
    void enfileirar(String para, String modelo, String assunto, String texto);

    boolean configurado();
}
