package br.com.nord_tool_backend.service;

/** SPEC-38 E01: job que envia os e-mails da fila. */
public interface EmailFilaService {

    /** Envia um lote de pendentes vencidos. Devolve quantos foram enviados. */
    int processar();
}
