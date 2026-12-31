package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.ComputadorListaDto;
import br.com.nord_tool_backend.service.ComputadorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/computadores")
@Tag(name = "Meu computador", description = "Presença e versão dos computadores com o NordTool Exe")
public class ComputadorReadController implements BaseResponse {

    private final ComputadorService service;

    @Operation(summary = "Meus computadores, com quem está online, a versão e a versão mínima do Exe")
    @GetMapping
    public ResponseEntity<ApiResponseBody<ComputadorListaDto>> listar() {
        return ok(service.listar());
    }
}
