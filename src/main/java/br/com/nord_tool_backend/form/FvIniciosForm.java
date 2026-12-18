package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Ciclos iniciados na Escadinha (torre + pavimento + ciclo), calculados pela grade e pelo modelo da obra. */
@Data
public class FvIniciosForm {
    @NotNull(message = "Envie os inícios")
    @Size(max = 5000, message = "Inícios demais de uma vez")
    private List<@Valid Item> inicios;

    /**
     * Falso: grava os inícios sem gerar as FVs pendentes (o ciclo acabou de ser configurado e quem configurou escolheu
     * "só os próximos inícios"). Vazio vale verdadeiro, como antes.
     */
    private Boolean gerarPendencias;

    @Data
    public static class Item {
        @NotNull(message = "Informe a torre")
        private Long idTorre;
        @NotBlank(message = "Informe o pavimento")
        @Pattern(regexp = "^[A-Za-z0-9_.-]{1,64}$", message = "Pavimento inválido")
        private String pavimento;
        @NotBlank(message = "Informe o ciclo")
        @Pattern(regexp = "^[A-Za-z0-9_.-]{1,64}$", message = "Ciclo inválido")
        private String ciclo;
    }
}
