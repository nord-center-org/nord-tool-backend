package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.BlocoVersaoDto;
import br.com.nord_tool_backend.service.BlocoVersaoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/blocos-notas/versoes")
@Tag(name = "Bloco de notas", description = "Versões anteriores do texto")
public class BlocoVersaoReadController implements BaseResponse {

    private final BlocoVersaoService service;

    @Operation(summary = "Versões anteriores (sem o conteúdo); recurso DOCUMENTO_CADERNO ou ARQUIVO_BLOCO")
    @GetMapping
    public ResponseEntity<ApiResponseBody<List<BlocoVersaoDto>>> listar(@RequestParam("recurso") String recurso, @RequestParam("id") Long id) {
        return ok(service.listar(recurso, id));
    }

    @Operation(summary = "Uma versão anterior, com o conteúdo")
    @GetMapping("/{idVersao}")
    public ResponseEntity<ApiResponseBody<BlocoVersaoDto>> abrir(@PathVariable Long idVersao) {
        return ok(service.abrir(idVersao));
    }
}
