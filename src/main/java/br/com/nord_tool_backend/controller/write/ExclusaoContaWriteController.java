package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.ExclusaoContaDto;
import br.com.nord_tool_backend.form.SolicitarExclusaoForm;
import br.com.nord_tool_backend.service.ExclusaoContaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/conta/exclusao")
@Tag(name = "Conta", description = "Os dados da própria pessoa")
public class ExclusaoContaWriteController implements BaseResponse {

    private final ExclusaoContaService service;

    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Pede a exclusão da minha conta (confirma com a senha; 15 dias para cancelar)")
    @PostMapping
    public ResponseEntity<ApiResponseBody<ExclusaoContaDto>> solicitar(@Valid @RequestBody SolicitarExclusaoForm form) {
        return created(service.solicitar(form));
    }

    @Operation(summary = "Cancela o pedido de exclusão em aberto")
    @DeleteMapping
    public ResponseEntity<ApiResponseBody<ExclusaoContaDto>> cancelar() {
        return ok(service.cancelar());
    }
}
