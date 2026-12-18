package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** SPEC-20 E02: a versão vigente de um texto legal. */
@Data @AllArgsConstructor @NoArgsConstructor
public class DocumentoVersaoDto {
    private String documento;
    private Integer versao;
}
