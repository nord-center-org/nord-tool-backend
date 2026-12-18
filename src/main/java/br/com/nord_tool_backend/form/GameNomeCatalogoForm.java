package br.com.nord_tool_backend.form;

import lombok.Data;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Data
public class GameNomeCatalogoForm {
    @NotBlank
    @Size(max = 160)
    private String nome;
}
