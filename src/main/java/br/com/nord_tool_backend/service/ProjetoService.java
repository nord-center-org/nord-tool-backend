package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.ProjetoDto;
import br.com.nord_tool_backend.form.ProjetoEntregaForm;

import java.util.List;

public interface ProjetoService {
    List<ProjetoDto.Pessoa> pessoas();

    List<ProjetoDto.Entrega> entregas();

    ProjetoDto.Entrega registrar(ProjetoEntregaForm form);

    void excluir(Long id);
}
