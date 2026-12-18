package br.com.nord_tool_backend.form;

import lombok.Data;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

/** O mesmo upload do compositor pode ser agendado uma única vez para a conta escolhida. */
@Data
public class MarketingFilaPrivadaForm extends MarketingPublicarForm {
    @Valid
    @NotNull
    private Opcoes filaPrivada;

    @Data
    public static class Opcoes {
        @NotNull private Instant agendarPara;
        private boolean confirmouTermos;
        private boolean marcaPropria;
        private boolean geradoPorIa;
    }
}
