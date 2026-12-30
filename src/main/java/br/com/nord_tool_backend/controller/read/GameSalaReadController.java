package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.GameSalaSnesResumoDto;
import br.com.nord_tool_backend.dto.GameSalaPrivacidadeDto;
import java.util.List;
import tools.jackson.databind.node.ObjectNode;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.GetMapping;
import br.com.nord_tool_backend.service.GameSalaService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/games/salas")
@Tag(name = "Games", description = "Salas do multiplayer (celular como controle)")
public class GameSalaReadController implements BaseResponse {
    private static final String DISPOSITIVO_SNES = "X-Nord-Snes-Device";
    private final GameSalaService service;

    @GetMapping
    public ResponseEntity<ApiResponseBody<List<GameSalaSnesResumoDto>>> salasNativas() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.salasNativas()).getBody());
    }

    @GetMapping("/snes")
    public ResponseEntity<ApiResponseBody<List<GameSalaSnesResumoDto>>> salasSnes() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.salasSnes()).getBody());
    }

    @GetMapping("/snes/{codigo}/quadros")
    public ResponseEntity<ApiResponseBody<ObjectNode>> quadrosSnes(@PathVariable String codigo,
                                                                   @RequestParam(defaultValue = "0") int desde,
            @RequestHeader(value = DISPOSITIVO_SNES, required = false) String dispositivo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.quadrosSnes(codigo, desde, dispositivo)).getBody());
    }

    @GetMapping("/snes/{codigo}/estado-inicial")
    public ResponseEntity<ApiResponseBody<ObjectNode>> estadoInicialSnes(@PathVariable String codigo,
            @RequestHeader(value = DISPOSITIVO_SNES, required = false) String dispositivo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.estadoInicialSnes(codigo, dispositivo)).getBody());
    }

    @GetMapping("/{codigo}/privacidade")
    public ResponseEntity<ApiResponseBody<GameSalaPrivacidadeDto>> privacidade(@PathVariable String codigo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.privacidade(codigo)).getBody());
    }

    @GetMapping("/avisos-wilddraw")
    public ResponseEntity<ApiResponseBody<ObjectNode>> avisosWilddraw() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.consultarAvisosWilddraw()).getBody());
    }
}
