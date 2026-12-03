package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.TreinamentoDto;
import br.com.nord_tool_backend.form.TreinamentoImportacaoForm;
import br.com.nord_tool_backend.form.TreinamentoModeloForm;

import java.util.List;

public interface TreinamentoService {
    List<TreinamentoDto.Modelo> modelos();

    TreinamentoDto.Modelo salvarModelo(Long id, TreinamentoModeloForm form);

    void excluirModelo(Long id);

    List<TreinamentoDto.Registro> registros();

    TreinamentoDto.Importacao importar(TreinamentoImportacaoForm form);

    void excluirRegistro(Long id);
}
