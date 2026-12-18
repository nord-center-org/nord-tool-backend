package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Data
public class DrumcamBilheteForm {
    @NotNull(message = "Informe o papel")
    @Pattern(regexp = "^(camera|controle)$", message = "Papel inválido")
    private String papel;

    @Size(max = 60, message = "Nome grande demais")
    private String nome;
}
