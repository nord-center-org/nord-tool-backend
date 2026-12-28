package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/**
 * Análise do passado e gasto sugerido para uma competência (SPEC-39 E09). A tela mostra a conta inteira: entradas,
 * reserva, limite e o fator que ajustou as medianas para caber no limite.
 */
@Data @AllArgsConstructor @NoArgsConstructor
public class FinanceiroAnaliseDto {
    /** yyyy-MM: o mês para o qual o gasto é sugerido. */
    private String competencia;
    /** Quantos meses antes dela tinham lançamento (até 6). */
    private int qtMesesAnalisados;
    /** RECORRENCIAS (entradas fixas cadastradas) | MEDIANA (mediana das entradas dos meses analisados) */
    private String cdOrigemEntradas;
    private BigDecimal vlEntradas;
    /** Percentual guardado das entradas (padrão 10). */
    private BigDecimal pcReserva;
    private BigDecimal vlReserva;
    /** Entradas menos a reserva: o que o sugerido pode somar. */
    private BigDecimal vlLimite;
    private BigDecimal vlSomaMedianas;
    /** 1 quando tudo cabe no limite; menor que 1 quando foi preciso cortar a parte variável (acima do fixo). */
    private BigDecimal fatorAjuste;
    private BigDecimal vlSomaSugerido;
    private List<FinanceiroAnaliseCategoriaDto> categorias;
}
