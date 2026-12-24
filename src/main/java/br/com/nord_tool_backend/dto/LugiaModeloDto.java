package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data @AllArgsConstructor @NoArgsConstructor
public class LugiaModeloDto {
    private String provedor;
    private String id;
    private String nome;
    /** Nome do provedor para o seletor e as mensagens: o frontend usa quando não conhece o id (SPEC-10 E02). */
    private String nomeProvedor;
    /** SPEC-10 E03: falso quando o modelo não recebe dado pessoal; o seletor o esconde numa conversa com dado sensível. */
    private boolean dadosPessoais;
}
