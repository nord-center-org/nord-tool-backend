package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.MapaMentalDto;

import java.util.List;
import java.util.Optional;

public interface MapaMentalRepository {

    List<MapaMentalDto> listar(String tipo, Long idUsuario);

    Optional<MapaMentalDto> buscar(Long id);

    long contar(Long idUsuario);

    Long inserir(Long idUsuario, String tipo, String titulo, String conteudo);

    int alterar(Long id, Long idUsuario, String titulo, String conteudo, Integer nrVersao);

    void excluir(Long id);
}
