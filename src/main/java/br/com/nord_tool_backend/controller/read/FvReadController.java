package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.FvDto;
import br.com.nord_tool_backend.service.FvService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/fvs")
@Tag(name = "FVs", description = "Controle de FVs por ciclo da Escadinha (obra escolhida)")
public class FvReadController implements BaseResponse {

    private final FvService service;

    @Operation(summary = "FVs que cada ciclo exige")
    @GetMapping("/config")
    public ResponseEntity<ApiResponseBody<List<FvDto.ConfigCiclo>>> config() {
        return ok(service.config());
    }

    @Operation(summary = "Inícios de ciclo registrados (torre + pavimento + ciclo)")
    @GetMapping("/inicios")
    public ResponseEntity<ApiResponseBody<List<FvDto.Inicio>>> inicios() {
        return ok(service.inicios());
    }

    @Operation(summary = "FVs da obra (pendentes de criar, abertas, aprovadas…)")
    @GetMapping("/registros")
    public ResponseEntity<ApiResponseBody<List<FvDto.Registro>>> registros() {
        return ok(service.registros());
    }

    @Operation(summary = "Histórico da FV: quem criou, colou o link, mudou o status ou abriu reinspeção")
    @GetMapping("/registros/{id}/historico")
    public ResponseEntity<ApiResponseBody<List<FvDto.Evento>>> historico(@PathVariable Long id) {
        return ok(service.historico(id));
    }
}
