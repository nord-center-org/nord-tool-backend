package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.MapaMentalDto;
import br.com.nord_tool_backend.service.MapaMentalService;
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
@RequestMapping("/api/v1/nord-tool/mapas-mentais")
@Tag(name = "Mapas mentais", description = "Mapas mentais pessoais e o Fluxo de atividades da equipe")
public class MapaMentalReadController implements BaseResponse {

    private final MapaMentalService service;

    @Operation(summary = "Mapas de um tipo (LIVRE: os seus; FLUXO: os da equipe), sem o conteúdo")
    @GetMapping
    public ResponseEntity<ApiResponseBody<List<MapaMentalDto>>> listar(@RequestParam(value = "tipo", required = false) String tipo) {
        return ok(service.listar(tipo));
    }

    @Operation(summary = "Um mapa com o conteúdo")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponseBody<MapaMentalDto>> abrir(@PathVariable Long id) {
        return ok(service.abrir(id));
    }
}
