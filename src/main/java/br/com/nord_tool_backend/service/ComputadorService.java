package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.ComputadorDto;
import br.com.nord_tool_backend.dto.ComputadorListaDto;
import br.com.nord_tool_backend.form.ComputadorComandoForm;
import br.com.nord_tool_backend.form.ComputadorPresencaForm;

/** Painel "Meu computador" (SPEC-40 E014): presença e versão dos aparelhos da pessoa. */
public interface ComputadorService {

    ComputadorDto registrarPresenca(ComputadorPresencaForm form);

    ComputadorListaDto listar();

    /** Pede um comando ao Exe de um computador da pessoa; ele recebe no próximo sinal (SPEC-40 E013). */
    ComputadorDto pedirComando(String cdAparelho, ComputadorComandoForm form);
}
