package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Lista das FVs que o ciclo exige (substitui a anterior; vale para os próximos inícios). */
@Data
public class FvConfigForm {
    @NotNull(message = "Envie a lista de FVs")
    @Size(max = 60, message = "No máximo 60 FVs por ciclo")
    private List<String> fvs;
}
