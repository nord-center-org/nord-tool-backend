package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.GameCartuchoDto;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GameBibliotecaRepository {
    List<GameCartuchoDto> listar();
    Optional<byte[]> abrir(UUID id);
    void serializarEscritas();
    Optional<GameCartuchoDto> buscarPorHash(String hash);
    long[] usoCatalogo();
    GameCartuchoDto inserir(Long dono, String nome, byte[] bytes, String hash);
    Optional<String> hashDoCartucho(UUID id);
    Optional<byte[]> capa(UUID id);
    Optional<GameCartuchoDto> trocarCapa(UUID id, byte[] bytes);
    boolean remover(UUID id);

    Optional<GameCartuchoDto> renomear(UUID id, String titulo);
}
