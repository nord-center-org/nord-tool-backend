package br.com.nord_tool_backend.form;

import lombok.Data;

/** Motivo de reabrir um dia fechado do diário (obrigatório; fica no histórico do dia). */
@Data
public class DiarioObraReaberturaForm {
    private String txMotivo;
}
