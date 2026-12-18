package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Todas as páginas do caderno na ordem nova. */
@Data
public class BlocoOrdemForm {
    @NotNull(message = "Informe a ordem das páginas")
    @Size(max = 500, message = "Páginas demais")
    private List<Long> ids;
}
