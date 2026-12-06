package br.com.nord_tool_backend.dto;

import lombok.Value;
import java.time.Instant;
import java.util.UUID;

@Value
public class GameCartuchoDto {
    UUID id;
    String nome;
    int bytes;
    String sha256;
    Instant criadoEm;
    int revisaoCapa;
}
