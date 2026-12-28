package br.com.nord_tool_backend.service.marketing;

import tools.jackson.databind.JsonNode;
import java.util.Optional;

/** Servidor ComfyUI do Estúdio IA (Marketing v4). As falhas viram {@code NegocioException} sem o endereço. */
public interface ComfyCliente {
    /** Há endereço do servidor configurado. */
    boolean configurado();

    /** Põe o workflow (formato API) na fila e devolve o {@code prompt_id}. */
    String enviar(JsonNode workflow);

    /** A entrada de {@code /history/{id}}, vazia enquanto o trabalho não terminou. */
    Optional<JsonNode> historico(String promptId);

    /** Baixa um arquivo de saída por {@code /view}. */
    byte[] baixar(String arquivo, String subpasta, String tipo);
}
