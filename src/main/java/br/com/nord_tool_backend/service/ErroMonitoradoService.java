package br.com.nord_tool_backend.service;

/** Leva os erros 5xx à ferramenta de captura de erros (SPEC-06 E03), sem dados pessoais (D2). */
public interface ErroMonitoradoService {

    /**
     * Registra o erro se o status for 5xx. Leva só a classe e os frames do erro, o método, a rota como padrão,
     * o {@code idCorrelacao} e a versão. Nunca lança exceção: uma falha no envio não muda a resposta.
     */
    void registrar(Throwable erro, int status, String metodo, String rotaPadrao);
}
