package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.CentralEquipeModoDto;
import br.com.nord_tool_backend.dto.CentralIntegranteDto;

import java.util.List;

public interface CentralEquipeService {
    List<CentralIntegranteDto> listarIntegrantes();

    CentralEquipeModoDto modo();
}
