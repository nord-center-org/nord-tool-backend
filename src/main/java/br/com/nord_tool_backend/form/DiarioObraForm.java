package br.com.nord_tool_backend.form;

import lombok.Data;

import java.time.LocalDate;

/** Abrir um dia do diário (dtDia; sem data, hoje) ou alterar o resumo. */
@Data
public class DiarioObraForm {
    private LocalDate dtDia;
    private String txResumo;
}
