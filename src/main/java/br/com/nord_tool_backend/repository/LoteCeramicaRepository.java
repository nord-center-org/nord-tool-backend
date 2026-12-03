package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.LoteCeramicaDto;
import br.com.nord_tool_backend.form.LoteCeramicaForm;

import java.util.List;
import java.util.Optional;

public interface LoteCeramicaRepository {
    List<LoteCeramicaDto> listar(Long idObra);

    Optional<LoteCeramicaDto> buscar(Long id, Long idObra);

    Long inserir(Long idObra, LoteCeramicaForm form, Long idUsuario);

    int alterar(Long id, Long idObra, LoteCeramicaForm form, Long idUsuario);

    int excluir(Long id, Long idObra);
}
