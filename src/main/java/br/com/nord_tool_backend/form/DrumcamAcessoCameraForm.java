package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Data
public class DrumcamAcessoCameraForm {
    @NotBlank @Size(max = 128)
    private String camera;

    @Email @Size(max = 254)
    private String email;

    private boolean todos;

    @NotNull
    private Integer minutos;
}
