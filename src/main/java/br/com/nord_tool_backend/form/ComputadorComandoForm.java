package br.com.nord_tool_backend.form;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ComputadorComandoForm {
    /** Um comando da lista fechada do Exe (hoje só MOSTRAR_NORDTOOL); o serviço recusa os outros. */
    @NotBlank(message = "Informe o comando")
    private String cdComando;
}
