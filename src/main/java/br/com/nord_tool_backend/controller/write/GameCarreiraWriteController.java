package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.GameCarreiraDto;
import br.com.nord_tool_backend.form.GameCarreiraForm;
import br.com.nord_tool_backend.service.GameCarreiraService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/games/carreiras/f1")
@Tag(name = "Games", description = "Carreira privada da Fórmula 1")
public class GameCarreiraWriteController implements BaseResponse {
    private final GameCarreiraService service;

    @PostMapping("/resultado")
    @Operation(summary = "Registra a ordem de chegada e aplica pontos e créditos da etapa")
    public ResponseEntity<ApiResponseBody<GameCarreiraDto>> registrarResultado(@Valid @RequestBody GameCarreiraForm.Resultado form) {
        return ok(service.registrarResultado(form));
    }

    @PostMapping("/melhorias")
    @Operation(summary = "Compra uma melhoria com créditos virtuais da própria carreira")
    public ResponseEntity<ApiResponseBody<GameCarreiraDto>> comprarMelhoria(@Valid @RequestBody GameCarreiraForm.Melhoria form) {
        return ok(service.comprarMelhoria(form));
    }

    @PostMapping("/avancar")
    @Operation(summary = "Abre o próximo campeonato depois da classificação final")
    public ResponseEntity<ApiResponseBody<GameCarreiraDto>> avancar(@Valid @RequestBody GameCarreiraForm form) {
        return ok(service.avancar(form));
    }
}
