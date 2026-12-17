package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Obra (fase) que a pessoa escolhe no Controle de Chaves: id estável vindo do banco e nome para mostrar. */
@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ObraControleChavesDto {
    private String idObra;
    private String nmObra;
}
