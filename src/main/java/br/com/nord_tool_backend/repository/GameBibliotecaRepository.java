package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.GameCartuchoDto;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GameBibliotecaRepository {
    List<GameCartuchoDto> listar(Long dono);
    Optional<byte[]> abrir(Long dono, UUID id);
    void serializarEscritas();
    Optional<GameCartuchoDto> buscarPorHash(Long dono, String hash);
    long[] usoConta(Long dono);
    long usoAmbiente();
    GameCartuchoDto inserir(Long dono, String nome, byte[] bytes, String hash);
    boolean remover(Long dono, UUID id);
}
