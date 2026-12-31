package br.com.nord_tool_backend.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ComputadorPresencaForm {
    /** Identificador que o Exe gera na instalação e guarda; o mesmo aparelho manda sempre o mesmo. */
    @NotBlank(message = "Informe o aparelho")
    @Pattern(regexp = "^[A-Za-z0-9-]{8,64}$", message = "Aparelho inválido")
    private String cdAparelho;

    @NotBlank(message = "Informe o nome do computador")
    @Size(max = 60, message = "O nome do computador tem no máximo 60 caracteres")
    private String nmAparelho;

    @NotBlank(message = "Informe a versão")
    @Pattern(regexp = "^\\d{1,4}\\.\\d{1,4}\\.\\d{1,4}$", message = "Versão inválida (use 1.2.3)")
    private String cdVersao;

    @NotBlank(message = "Informe a plataforma")
    @Pattern(regexp = "^exe$", message = "Plataforma inválida")
    private String cdPlataforma;
}
