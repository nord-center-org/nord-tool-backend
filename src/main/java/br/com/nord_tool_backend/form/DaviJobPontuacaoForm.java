package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Data
public class DaviJobPontuacaoForm {
    @NotNull(message = "Informe os pontos")
    @Min(value = 0, message = "Pontos inválidos")
    @Max(value = 10000, message = "Pontos inválidos")
    private Integer nrPontos;
}
