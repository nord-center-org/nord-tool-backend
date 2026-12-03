package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Código da Sala de Voz e o bilhete de uso único para abrir o WebSocket dela. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DrumcamVozSalaDto {
    private String codigo;
    private String bilhete;
}
