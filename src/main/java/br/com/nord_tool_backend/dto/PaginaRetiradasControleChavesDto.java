package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Uma página do histórico e o total de retiradas que atendem aos filtros. */
@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class PaginaRetiradasControleChavesDto {
    private List<RetiradaControleChavesDto> itens;
    private Long total;
    private Integer pagina;
    private Integer limite;
}
