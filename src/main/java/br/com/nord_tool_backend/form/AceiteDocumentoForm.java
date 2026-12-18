package br.com.nord_tool_backend.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** SPEC-20 E02: o texto legal e a versão que a pessoa leu e aceitou. */
@Data
public class AceiteDocumentoForm {
    @NotBlank(message = "Informe o documento")
    @Size(max = 30, message = "Documento inválido")
    private String documento;

    @NotNull(message = "Informe a versão")
    @Positive(message = "Versão inválida")
    private Integer versao;
}
