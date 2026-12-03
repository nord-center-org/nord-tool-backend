package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.ArquivoResponse;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.PendenciaCanteiroDto;
import br.com.nord_tool_backend.service.PendenciaCanteiroService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/pendencias-canteiro")
@Tag(name = "Pendências de canteiro", description = "Mapeamento de pendências do canteiro da obra escolhida")
public class PendenciaCanteiroReadController implements BaseResponse {

    private final PendenciaCanteiroService service;

    @Operation(summary = "Lista as pendências abertas e as corrigidas hoje (todas=true traz o histórico)")
    @GetMapping
    public ResponseEntity<ApiResponseBody<List<PendenciaCanteiroDto>>> listar(@RequestParam(defaultValue = "false") boolean todas) {
        return ok(service.listar(todas));
    }

    @Operation(summary = "Foto de um registro da pendência")
    @GetMapping("/fotos/{idRegistro}")
    public ResponseEntity<byte[]> foto(@PathVariable Long idRegistro, @RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch) {
        return ArquivoResponse.imagem(service.foto(idRegistro), ifNoneMatch);
    }
}
