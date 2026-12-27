package br.com.nord_tool_backend.service.financeiro.importacao;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Uma linha do extrato já lida: data, descrição e valor com sinal (positivo entra, negativo sai).
 * Nunca vai para o log: é dado financeiro da pessoa.
 */
public record MovimentoExtrato(LocalDate data, String descricao, BigDecimal valor) {

    public boolean entrada() {
        return valor.signum() > 0;
    }
}
