package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.GameTelemetriaDto;
import br.com.nord_tool_backend.service.GameTelemetriaService;
import io.swagger.v3.oas.annotations.Operation;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/games/telemetria")
public class GameTelemetriaReadController implements BaseResponse {
    private final GameTelemetriaService service;

    @GetMapping
    @Operation(summary = "Consulta agregados voláteis, apenas administração de Games")
    public ResponseEntity<ApiResponseBody<List<GameTelemetriaDto>>> painel() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.painel()).getBody());
    }
}
