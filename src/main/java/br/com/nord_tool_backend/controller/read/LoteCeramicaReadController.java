package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.LoteCeramicaDto;
import br.com.nord_tool_backend.service.LoteCeramicaService;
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
@RequestMapping("/api/v1/nord-tool/lotes-ceramica")
@Tag(name = "Lote de cerâmica", description = "Controle de lotes de cerâmica da obra")
public class LoteCeramicaReadController implements BaseResponse {

    private final LoteCeramicaService service;

    @Operation(summary = "Lotes da obra escolhida")
    @GetMapping
    public ResponseEntity<ApiResponseBody<List<LoteCeramicaDto>>> listar() {
        return ok(service.listar());
    }
}
