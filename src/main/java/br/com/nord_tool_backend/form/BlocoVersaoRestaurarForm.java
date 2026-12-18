package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.NotNull;

/** Restaurar uma versão: a versão atual que a tela tem (trava contra salvar por cima de outra pessoa). */
@Data
public class BlocoVersaoRestaurarForm {
    @NotNull(message = "Informe a versão atual (nrVersao)")
    private Integer nrVersao;
}
