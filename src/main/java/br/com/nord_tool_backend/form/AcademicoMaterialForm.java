package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Data
public class AcademicoMaterialForm {
    @NotBlank(message = "Escolha o tipo")
    @Pattern(regexp = "^(CADERNO|PLANILHA|DOCUMENTO)$", message = "Tipo inválido")
    private String cdTipo;
    @NotBlank(message = "Dê um nome")
    @Size(max = 120, message = "O nome tem no máximo 120 caracteres")
    private String nmTitulo;
}
