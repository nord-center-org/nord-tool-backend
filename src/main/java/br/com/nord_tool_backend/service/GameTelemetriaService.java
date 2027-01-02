package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.GameTelemetriaDto;
import br.com.nord_tool_backend.form.GameTelemetriaForm;
import java.util.List;

public interface GameTelemetriaService {
    void receber(GameTelemetriaForm form);
    List<GameTelemetriaDto> painel();
}
