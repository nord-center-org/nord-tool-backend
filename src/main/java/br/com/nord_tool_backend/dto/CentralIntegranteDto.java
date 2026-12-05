package br.com.nord_tool_backend.dto;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Builder;
import lombok.Getter;
import lombok.Singular;

import java.util.List;

@Getter
@Builder
public class CentralIntegranteDto {
    private final String slug;
    private final String nome;
    private final String sobrenome;
    private final String cargo;
    private final String historia;
    private final List<String> especialidades;
    private final String natureza;
    private final String provedor;
    private final String identificacao;
    private final String cor;
    private final int ordem;
    private final int versao;
    private final JsonNode posicaoCena;
    @Singular("avatar")
    private final List<CentralAvatarDto> avatares;
}
