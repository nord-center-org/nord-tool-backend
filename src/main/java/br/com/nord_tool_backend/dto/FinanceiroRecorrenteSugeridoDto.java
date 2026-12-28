package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** Entrada ou saída que se repete todo mês e ainda não é recorrência (SPEC-39 E07). Confirmar cria a recorrência. */
@Data @AllArgsConstructor @NoArgsConstructor
public class FinanceiroRecorrenteSugeridoDto {
    private String dsPadrao;
    /** A descrição do último mês, como veio. */
    private String dsExemplo;
    /** ENTRADA | SAIDA */
    private String cdTipo;
    private Long idCategoria;
    private String nmCategoria;
    private Long idPessoa;
    /** A mediana dos meses em que apareceu. */
    private BigDecimal vlSugerido;
    /** O dia do mês mais comum (até 28). */
    private Integer nrDia;
    private int qtMeses;
}
