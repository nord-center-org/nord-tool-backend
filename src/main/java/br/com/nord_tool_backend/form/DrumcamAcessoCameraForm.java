package br.com.nord_tool_backend.form;

import lombok.Data;

import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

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
