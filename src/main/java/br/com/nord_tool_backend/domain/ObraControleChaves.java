package br.com.nord_tool_backend.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Fase de obra que a pessoa pode escolher no Controle de Chaves (a "obra" da tela, ex.: Nord 1). */
@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ObraControleChaves {
    private Long idFase;
    private String nmFase;
    private String cdFase;
    private Long idObra;
    private String nmObra;
}
