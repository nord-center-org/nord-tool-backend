package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.Min;

@Data
public class RelatorioFotoPosicaoForm {
    private Integer deslocamento;

    @Min(value = 1, message = "O item de destino deve ser válido")
    private Long idItemDestino;
}
