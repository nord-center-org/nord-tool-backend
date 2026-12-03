package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.ProjetoDto;
import br.com.nord_tool_backend.service.ProjetoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/projetos")
@Tag(name = "Projetos", description = "Controle de projetos: entregas de folhas da obra escolhida")
public class ProjetoReadController implements BaseResponse {

    private final ProjetoService service;

    @Operation(summary = "Pessoas ativas no TRC da obra (para o campo Liberado para)")
    @GetMapping("/pessoas")
    public ResponseEntity<ApiResponseBody<List<ProjetoDto.Pessoa>>> pessoas() {
        return ok(service.pessoas());
    }

    @Operation(summary = "Entregas de folhas, da mais recente para a mais antiga, com a ordem da entrega (1ª, 2ª…)")
    @GetMapping("/entregas")
    public ResponseEntity<ApiResponseBody<List<ProjetoDto.Entrega>>> entregas() {
        return ok(service.entregas());
    }
}
