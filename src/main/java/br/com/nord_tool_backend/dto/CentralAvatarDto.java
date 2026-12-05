package br.com.nord_tool_backend.dto;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class CentralAvatarDto {
    private final String estado;
    private final String formato;
    private final Integer fps;
    private final Integer duracaoMs;
    private final Integer tamanhoBytes;
    private final String etag;
    private final JsonNode camadas;
}
