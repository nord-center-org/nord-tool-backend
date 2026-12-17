package br.com.nord_tool_backend.domain.enums;

import java.util.Locale;

public enum StatusRequisicaoChaveEnum {
    /** Em campo. */
    ABERTO,
    /** Devolvida ao quadro. */
    RECEBIDO,
    /** Lançamento feito por engano, cancelado por um administrador do módulo; não conta em nenhum número. */
    CANCELADO;

    public static StatusRequisicaoChaveEnum from(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Status da requisição de chave não informado");
        }
        return valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}
