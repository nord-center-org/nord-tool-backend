package br.com.nord_tool_backend.dto;

import java.time.LocalDateTime;
import lombok.Value;

@Value
public class GamesBanimentoDto {
    Long id;
    Long idUsuario;
    LocalDateTime inicio;
    LocalDateTime fim;
    String motivo;
}
