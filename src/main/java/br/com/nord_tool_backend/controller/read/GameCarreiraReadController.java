package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.GameCarreiraDto;
import br.com.nord_tool_backend.service.GameCarreiraService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/games/carreiras/f1")
@Tag(name = "Games", description = "Carreira privada da Fórmula 1")
public class GameCarreiraReadController implements BaseResponse {
    private final GameCarreiraService service;

    @GetMapping
    @Operation(summary = "Progresso individual e pontos do campeonato atual, sem ranking global")
    public ResponseEntity<ApiResponseBody<GameCarreiraDto>> minha() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.minha()).getBody());
    }
}
