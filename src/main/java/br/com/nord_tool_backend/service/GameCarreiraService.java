package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.GameCarreiraDto;
import br.com.nord_tool_backend.form.GameCarreiraForm;

public interface GameCarreiraService {
    GameCarreiraDto minha();
    GameCarreiraDto registrarResultado(GameCarreiraForm.Resultado form);
    GameCarreiraDto comprarMelhoria(GameCarreiraForm.Melhoria form);
    GameCarreiraDto avancar(GameCarreiraForm form);
}
