package br.com.nord_tool_backend.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class GamesRecursoForm {
    @NotBlank(message = "Explique o seu recurso")
    @Size(max = 1000, message = "Use até 1000 caracteres")
    private String texto;
}
