package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** Um grupo de lançamentos importados ainda em "A classificar", com a mesma descrição (SPEC-39 E05). */
@Data @AllArgsConstructor @NoArgsConstructor
public class FinanceiroSugestaoCategoriaDto {
    /** A descrição normalizada: vira o padrão da regra. */
    private String dsPadrao;
    /** ENTRADA | SAIDA */
    private String cdTipo;
    private int qtLancamentos;
    private BigDecimal vlTotal;
    /** Uma descrição como veio do extrato, para a pessoa reconhecer. */
    private String dsExemplo;
}
