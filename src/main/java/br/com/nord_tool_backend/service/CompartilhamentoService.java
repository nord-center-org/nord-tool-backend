package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.AcessoArquivoDto;
import br.com.nord_tool_backend.dto.AlvosCompartilhamentoDto;
import br.com.nord_tool_backend.dto.CompartilhamentoHistoricoDto;
import br.com.nord_tool_backend.form.ArquivoCompartilhamentoForm;

import java.util.List;

/** Compartilhar arquivos com pessoas, equipes e obras (features/compartilhamento/v1.md). */
public interface CompartilhamentoService {

    /** "Quem tem acesso": o dono e quem tem acesso veem. */
    AcessoArquivoDto acessos(String recurso, Long id);

    /** Só o dono dá ou muda o acesso. */
    AcessoArquivoDto definir(String recurso, Long id, ArquivoCompartilhamentoForm form);

    /** O dono tira o acesso; o administrador do módulo também (sem passar a ver o conteúdo). */
    AcessoArquivoDto remover(String recurso, Long id, String alcance, Long alvo);

    /** Dono ou administrador do módulo. */
    List<CompartilhamentoHistoricoDto> historico(String recurso, Long id);

    /** Pessoas, equipes e obras de quem está compartilhando. */
    AlvosCompartilhamentoDto alvos(String recurso);
}
