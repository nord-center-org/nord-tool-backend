package br.com.nord_tool_backend.form;

import lombok.Data;

/** Legenda e posição de uma foto do diário. */
@Data
public class DiarioObraFotoForm {
    private String txLegenda;
    private Integer nrOrdem;
}
