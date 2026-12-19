package br.com.nord_tool_backend.dto;

import java.time.LocalDateTime;
import lombok.Value;

@Value
public class GamesRecursoDto {
    Long id;
    Long idBanimento;
    Long idUsuario;
    LocalDateTime fimBanimento;
    String motivo;
    String texto;
    LocalDateTime criacao;
}
