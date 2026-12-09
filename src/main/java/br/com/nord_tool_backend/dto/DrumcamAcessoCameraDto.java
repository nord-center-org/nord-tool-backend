package br.com.nord_tool_backend.dto;

import lombok.Value;

import java.time.Instant;

/** Convite temporário da câmera ao vivo, nunca dá acesso aos comandos ou às gravações. */
@Value
public class DrumcamAcessoCameraDto {
    String id;
    String camera;
    String nomeCamera;
    String conta;
    Instant expiraEm;
    boolean enviado;
    boolean todos;
}
