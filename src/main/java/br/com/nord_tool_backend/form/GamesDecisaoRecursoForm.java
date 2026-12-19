package br.com.nord_tool_backend.form;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class GamesDecisaoRecursoForm {
    @NotNull(message = "Diga se o recurso é aceito")
    private Boolean aceito;
    @Size(max = 500, message = "Use até 500 caracteres na resposta")
    private String resposta;
}
