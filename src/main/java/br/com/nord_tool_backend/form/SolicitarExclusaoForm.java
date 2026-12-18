package br.com.nord_tool_backend.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** SPEC-20 E05: a senha atual confirma que é a própria pessoa pedindo a exclusão. */
@Data
public class SolicitarExclusaoForm {
    @NotBlank(message = "Informe a sua senha")
    @Size(max = 200, message = "Senha inválida")
    private String senha;
}
