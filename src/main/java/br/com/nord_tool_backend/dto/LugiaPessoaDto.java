package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** v5: pessoa com quem dá para conversar dentro do chat da Lugia. */
@Data @AllArgsConstructor @NoArgsConstructor
public class LugiaPessoaDto {
    private Long id;
    private String nome;
}
