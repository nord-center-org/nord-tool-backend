package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/** Uma categoria de saída na análise do passado (SPEC-39 E09), com a conta do valor sugerido. */
@Data @AllArgsConstructor @NoArgsConstructor
public class FinanceiroAnaliseCategoriaDto {
    private Long idCategoria;
    private String nmCategoria;
    private BigDecimal vlMedia3;
    private BigDecimal vlMedia6;
    private BigDecimal vlMediana6;
    /** SUBINDO | ESTAVEL | CAINDO: média dos 3 meses mais novos contra a dos 3 anteriores. */
    private String cdTendencia;
    /** Meses (yyyy-MM) com gasto a mais de 50% da mediana, para cima ou para baixo. */
    private List<String> mesesForaDaCurva;
    /** O que já está fixo para o mês: recorrências de saída ativas na categoria. */
    private BigDecimal vlProjetado;
    /** O projetado mais a parte da mediana acima dele, vezes o fator de ajuste. */
    private BigDecimal vlSugerido;
}
