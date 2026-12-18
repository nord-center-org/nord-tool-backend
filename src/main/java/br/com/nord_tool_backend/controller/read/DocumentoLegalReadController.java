package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.DocumentoVersaoDto;
import br.com.nord_tool_backend.service.AceiteDocumentoService;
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
@RequestMapping("/api/v1/nord-tool/publico/documentos")
@Tag(name = "Textos legais", description = "Versões vigentes da Política de Privacidade e dos Termos")
public class DocumentoLegalReadController implements BaseResponse {

    private final AceiteDocumentoService service;

    @Operation(summary = "Versão vigente de cada texto legal (sem login)")
    @GetMapping
    public ResponseEntity<ApiResponseBody<List<DocumentoVersaoDto>>> vigentes() {
        return ok(service.vigentes());
    }
}
