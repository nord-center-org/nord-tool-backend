package br.com.nord_tool_backend.form;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/** Cancelamento de um lançamento feito por engano. */
@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class CancelamentoControleChavesForm {
    @NotBlank
    @Size(max = 300)
    private String txMotivoCancelamento;
}
