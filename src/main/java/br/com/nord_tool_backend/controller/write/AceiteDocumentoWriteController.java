package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.MensagemDto;
import br.com.nord_tool_backend.form.AceiteDocumentoForm;
import br.com.nord_tool_backend.service.AceiteDocumentoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/conta/aceites")
@Tag(name = "Conta", description = "Os dados da própria pessoa")
public class AceiteDocumentoWriteController implements BaseResponse {

    private final AceiteDocumentoService service;

    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Aceita a versão vigente de um texto legal")
    @PostMapping
    public ResponseEntity<ApiResponseBody<MensagemDto>> aceitar(@Valid @RequestBody AceiteDocumentoForm form) {
        return created(service.aceitar(form));
    }
}
