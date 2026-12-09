package br.com.nord_tool_backend.form;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/** Token do link de confirmação de e-mail (acessos v4). */
@Data
public class ConfirmarEmailForm {
    @NotBlank(message = "Link inválido")
    @Size(max = 200, message = "Link inválido")
    private String token;
}
