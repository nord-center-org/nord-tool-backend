package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.ExclusaoContaDto;
import br.com.nord_tool_backend.form.SolicitarExclusaoForm;

/** SPEC-20 E05: pedir, consultar e cancelar a exclusão da própria conta. */
public interface ExclusaoContaService {
    ExclusaoContaDto situacao();
    ExclusaoContaDto solicitar(SolicitarExclusaoForm form);
    ExclusaoContaDto cancelar();

    /** Job diário: executa os pedidos cujo prazo de cancelamento passou. Devolve quantos foram executados. */
    int executarVencidos();
}
