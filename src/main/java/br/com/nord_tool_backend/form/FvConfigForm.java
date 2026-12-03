package br.com.nord_tool_backend.form;

import lombok.Data;

import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.util.List;

/** Lista das FVs que o ciclo exige (substitui a anterior; vale para os próximos inícios). */
@Data
public class FvConfigForm {
    @NotNull(message = "Envie a lista de FVs")
    @Size(max = 60, message = "No máximo 60 FVs por ciclo")
    private List<String> fvs;
}
