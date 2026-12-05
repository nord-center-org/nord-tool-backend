package br.com.nord_tool_backend.dto;

import lombok.Data;

import java.time.LocalDateTime;

/** Mudança de acesso: de qual nível para qual (nulo = sem acesso), quem fez e quando. */
@Data
public class CompartilhamentoHistoricoDto {
    private String cdAlcance;
    private Long idAlvo;
    private String nmAlvo;
    private String cdNivelAntes;
    private String cdNivelDepois;
    private String nmAutor;
    private LocalDateTime dhRegistro;
}
