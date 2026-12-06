package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.GameCartuchoDto;
import java.util.List;
import java.util.UUID;

public interface GameBibliotecaService {
    int TAMANHO_MAXIMO = 8 * 1024 * 1024 + 512;
    List<GameCartuchoDto> listar();
    byte[] abrir(UUID id);
    GameCartuchoDto salvar(String arquivo, byte[] bytes, boolean distribuicaoConfirmada);
    void remover(UUID id);
}
