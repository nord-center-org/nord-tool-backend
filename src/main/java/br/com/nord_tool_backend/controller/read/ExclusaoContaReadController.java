package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.ExclusaoContaDto;
import br.com.nord_tool_backend.service.ExclusaoContaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/conta/exclusao")
@Tag(name = "Conta", description = "Os dados da própria pessoa")
public class ExclusaoContaReadController implements BaseResponse {

    private final ExclusaoContaService service;

    @Operation(summary = "Situação do pedido de exclusão da minha conta")
    @GetMapping
    public ResponseEntity<ApiResponseBody<ExclusaoContaDto>> situacao() {
        return ok(service.situacao());
    }
}
