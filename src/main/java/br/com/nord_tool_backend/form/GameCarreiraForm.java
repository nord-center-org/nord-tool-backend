package br.com.nord_tool_backend.form;

import lombok.Data;
import lombok.EqualsAndHashCode;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;

@Data
public class GameCarreiraForm {
    @NotNull
    @PositiveOrZero
    private Long revisao;

    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class Resultado extends GameCarreiraForm {
        @NotNull
        @Size(min = 6, max = 6)
        private List<@NotNull Integer> ordem;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class Melhoria extends GameCarreiraForm {
        @NotNull
        @Pattern(regexp = "motor|aderencia|turbo")
        private String tipo;
    }
}
