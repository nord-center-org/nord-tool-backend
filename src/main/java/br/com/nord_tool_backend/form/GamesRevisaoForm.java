package br.com.nord_tool_backend.form;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class GamesRevisaoForm {
    @NotNull(message = "Diga se a denúncia procede")
    private Boolean procedente;
    /** Dias de banimento quando procede; 0 registra a decisão sem banir. */
    @Min(value = 0, message = "Use de 0 a 30 dias")
    @Max(value = 30, message = "Use de 0 a 30 dias")
    private int dias;
}
