package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.TreinamentoDto;
import br.com.nord_tool_backend.service.TreinamentoService;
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
@RequestMapping("/api/v1/nord-tool/treinamentos")
@Tag(name = "Treinamentos", description = "Controle de treinamentos (TRC) da obra escolhida")
public class TreinamentoReadController implements BaseResponse {

    private final TreinamentoService service;

    @Operation(summary = "Modelos de importação da obra")
    @GetMapping("/modelos")
    public ResponseEntity<ApiResponseBody<List<TreinamentoDto.Modelo>>> modelos() {
        return ok(service.modelos());
    }

    @Operation(summary = "Funcionários × treinamentos da obra")
    @GetMapping("/registros")
    public ResponseEntity<ApiResponseBody<List<TreinamentoDto.Registro>>> registros() {
        return ok(service.registros());
    }
}
