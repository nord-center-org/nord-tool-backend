package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.CentralEntregasDto;
import br.com.nord_tool_backend.dto.CentralEquipeModoDto;
import br.com.nord_tool_backend.dto.CentralIntegranteDto;
import br.com.nord_tool_backend.service.CentralEntregasService;
import br.com.nord_tool_backend.service.CentralEquipeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/central-equipe")
@Tag(name = "Central da Equipe")
public class CentralEquipeReadController implements BaseResponse {
    private final CentralEquipeService service;
    private final CentralEntregasService entregas;

    @Operation(summary = "Lista integrantes ativos e metadados de avatares, sem arquivos")
    @GetMapping("/integrantes")
    public ResponseEntity<ApiResponseBody<List<CentralIntegranteDto>>> integrantes() {
        return ok(service.listarIntegrantes());
    }

    @Operation(summary = "Informa se a Central exibe cenas ilustrativas ou atividades reais")
    @GetMapping("/modo")
    public ResponseEntity<ApiResponseBody<CentralEquipeModoDto>> modo() {
        return ok(service.modo());
    }

    @Operation(summary = "PRs e Actions dos repositórios NordTool (ADMIN da Central)")
    @GetMapping("/entregas")
    public ResponseEntity<ApiResponseBody<CentralEntregasDto>> entregas() {
        return ok(entregas.entregas());
    }

    @GetMapping("/entregas/repos/{repo}/runs/{runId}/jobs")
    public ResponseEntity<ApiResponseBody<List<CentralEntregasDto.Job>>> jobs(@PathVariable String repo, @PathVariable long runId) {
        return ok(entregas.jobs(repo, runId));
    }
}
