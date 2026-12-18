package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Prato lançado num dia (também serve para salvar uma receita, sem a data). */
@Data
public class DietaPratoForm {
    /** yyyy-MM-dd; obrigatório no prato, ignorado na receita. */
    private LocalDate dtPrato;

    @NotBlank(message = "Informe o nome")
    @Size(max = 80, message = "O nome deve ter no máximo 80 caracteres")
    private String nmPrato;

    @Valid
    @NotNull(message = "Informe os alimentos")
    @Size(min = 1, max = 60, message = "De 1 a 60 alimentos")
    private List<DietaItemForm> itens = new ArrayList<>();
}
