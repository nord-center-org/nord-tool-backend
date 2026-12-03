package br.com.nord_tool_backend.form;

import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import java.util.List;

/** Ciclos iniciados na Escadinha (torre + pavimento + ciclo), calculados pela grade e pelo modelo da obra. */
@Data
public class FvIniciosForm {
    @NotNull(message = "Envie os inícios")
    @Size(max = 5000, message = "Inícios demais de uma vez")
    private List<@Valid Item> inicios;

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
