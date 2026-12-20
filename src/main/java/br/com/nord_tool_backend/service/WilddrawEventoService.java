package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.WilddrawEventoDto.*;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.UUID;

public interface WilddrawEventoService {
    Visao consultar(String edicao);
    Tentativa iniciar(String edicao);
    Resultado finalizar(UUID tentativa, JsonNode quadros);
}
