package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** SAC v6: quem abriu diz por que o chamado resolvido não resolveu. */
@Data
public class SacReabrirForm {
    @NotBlank(message = "Diga o que não resolveu")
    @Size(max = 4000, message = "O motivo deve ter no máximo 4000 caracteres")
    private String txMotivo;
}
