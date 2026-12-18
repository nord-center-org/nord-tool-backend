package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.service.ModeloEmailService.Modelo;

import java.util.Map;

/**
 * E-mails com a marca (SPEC-38 E02). {@link #enfileirar} é o caminho normal: grava na fila, na transação de quem chama,
 * e o {@link EmailFilaService} envia depois. {@link #enviar} manda na hora e só fica para quem precisa do resultado
 * (a senha provisória do administrador, decisão P3) ou não pode deixar o endereço na fila (a conta excluída).
 */
public interface EmailService {

    /** Devolve true se a mensagem foi entregue ao provedor. Sem envio configurado, só registra no log. */
    boolean enviar(String para, Modelo modelo, Map<String, String> parametros);

    /** Os parâmetros são conferidos na hora (falha em teste, não no envio) e vão cifrados para a fila. */
    void enfileirar(String para, Modelo modelo, Map<String, String> parametros);

    boolean configurado();
}
