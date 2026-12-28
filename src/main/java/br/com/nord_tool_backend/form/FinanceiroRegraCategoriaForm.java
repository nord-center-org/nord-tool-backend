package br.com.nord_tool_backend.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** "Movimentações com esta descrição vão para esta categoria" (SPEC-39 E05). */
@Data
public class FinanceiroRegraCategoriaForm {
    @NotBlank(message = "Informe a descrição")
    @Size(max = 200, message = "A descrição deve ter no máximo 200 caracteres")
    private String dsPadrao;

    @NotBlank(message = "Informe se é entrada ou saída")
    private String cdTipo;

    @NotNull(message = "Informe a categoria")
    private Long idCategoria;
}
