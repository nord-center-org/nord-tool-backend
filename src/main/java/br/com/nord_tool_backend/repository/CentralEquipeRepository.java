package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.CentralIntegranteDto;

import java.util.List;

public interface CentralEquipeRepository {
    List<CentralIntegranteDto> listarAtivos();
}
