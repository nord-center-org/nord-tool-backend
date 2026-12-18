package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** SAC v6: mensagem nova na conversa do chamado. */
@Data
public class SacMensagemForm {
    @NotBlank(message = "Escreva a mensagem")
    @Size(max = 4000, message = "A mensagem deve ter no máximo 4000 caracteres")
    private String txMensagem;
}
