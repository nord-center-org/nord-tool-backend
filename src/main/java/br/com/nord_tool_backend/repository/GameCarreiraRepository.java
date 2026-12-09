package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.GameCarreiraDto;

import java.util.Optional;

public interface GameCarreiraRepository {
    Optional<GameCarreiraDto> buscar(Long idUsuario, String jogo);
    boolean gravar(Long idUsuario, String jogo, long revisaoAnterior, GameCarreiraDto carreira);
}
