package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.LoteCeramicaDto;
import br.com.nord_tool_backend.form.LoteCeramicaForm;

import java.util.List;

public interface LoteCeramicaService {
    List<LoteCeramicaDto> listar();

    LoteCeramicaDto criar(LoteCeramicaForm form);

    LoteCeramicaDto alterar(Long id, LoteCeramicaForm form);

    void excluir(Long id);
}
