package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.WilddrawEventoDto.*;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.service.WilddrawEventoService;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/games/wilddraw-eventos")
public class WilddrawEventoReadController implements BaseResponse {
    private static final int MAX_BYTES = 400_000;
    private final WilddrawEventoService service;
    private final ObjectMapper json;

    @GetMapping("/{edicao}")
    public ResponseEntity<ApiResponseBody<Visao>> consultar(@PathVariable String edicao) {
        return ok(service.consultar(edicao));
    }
}
