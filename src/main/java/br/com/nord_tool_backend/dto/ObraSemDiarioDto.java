package br.com.nord_tool_backend.dto;

import lombok.Data;

/** Obra que usa o diário e ainda não registrou o dia (lembrete do fim da tarde). */
@Data
public class ObraSemDiarioDto {
    private Long idObra;
    private String nmObra;
}
