package br.com.nord_tool_backend.form;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.util.List;

/** Mesmo status para várias FVs de uma vez (ex.: pavimento inteiro aprovado depois da inspeção). */
@Data
public class FvStatusLoteForm {
    @NotEmpty(message = "Selecione ao menos uma FV")
    @Size(max = 500, message = "No máximo 500 FVs de uma vez")
    private List<@NotNull Long> ids;
    @NotBlank(message = "Informe o status")
    private String status;
    /** Obrigatório quando o status é Cancelada. */
    @Size(max = 300, message = "O motivo pode ter no máximo 300 caracteres")
    private String motivo;
}
