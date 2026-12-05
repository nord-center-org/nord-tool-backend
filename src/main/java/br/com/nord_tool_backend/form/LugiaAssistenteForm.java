package br.com.nord_tool_backend.form;

import lombok.Data;

/** v7: liga (ou desliga, com {@code null}) a ficha de um assistente ao login de uma pessoa do NordTool. */
@Data
public class LugiaAssistenteForm {
    private Long idUsuario;
}
