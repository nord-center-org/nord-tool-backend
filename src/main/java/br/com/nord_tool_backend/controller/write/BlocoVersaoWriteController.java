package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.form.BlocoVersaoRestaurarForm;
import br.com.nord_tool_backend.service.BlocoVersaoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import java.util.Collections;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/blocos-notas/versoes")
@Tag(name = "Bloco de notas", description = "Versões anteriores do texto")
public class BlocoVersaoWriteController implements BaseResponse {

    private final BlocoVersaoService service;

    @Operation(summary = "Restaura uma versão anterior (a atual é guardada antes); devolve a nova versão do arquivo")
    @PostMapping("/{idVersao}/restaurar")
    public ResponseEntity<ApiResponseBody<Map<String, Integer>>> restaurar(@PathVariable Long idVersao, @Valid @RequestBody BlocoVersaoRestaurarForm form) {
        return ok(Collections.singletonMap("nrVersao", service.restaurar(idVersao, form.getNrVersao())));
    }
}
