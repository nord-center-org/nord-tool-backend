package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.GameSalaDto;
import br.com.nord_tool_backend.dto.GameSalaPrivacidadeDto;
import br.com.nord_tool_backend.form.GameSalaEntradaForm;
import br.com.nord_tool_backend.dto.GameSalaSnesResumoDto;
import java.util.List;
import tools.jackson.databind.node.ObjectNode;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import br.com.nord_tool_backend.form.GameSalaForm;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import java.io.IOException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import br.com.nord_tool_backend.service.GameSalaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/games/salas")
@Tag(name = "Games", description = "Salas do multiplayer (celular como controle)")
public class GameSalaWriteController implements BaseResponse {

    private static final String DISPOSITIVO_SNES = "X-Nord-Snes-Device";
    private final GameSalaService service;

    @Operation(summary = "Abre uma sala; quem abre hospeda na tela grande")
    @PostMapping
    public ResponseEntity<ApiResponseBody<GameSalaDto>> criar(@Valid @RequestBody GameSalaForm form,
            @RequestHeader(value = DISPOSITIVO_SNES, required = false) String dispositivo) {
        return ok(service.criar(form.getJogo(), dispositivo));
    }

    @Operation(summary = "Entra (ou volta) numa sala pelo código e recebe o bilhete do WebSocket")
    @PostMapping("/{codigo}/entrar")
    public ResponseEntity<ApiResponseBody<GameSalaDto>> entrar(@PathVariable String codigo,
            @Valid @RequestBody(required = false) GameSalaEntradaForm form) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ok(form == null || form.getConvite() == null ? service.entrar(codigo) : service.entrar(codigo, form.getConvite())).getBody());
    }

    @GetMapping("/{codigo}/privacidade")
    public ResponseEntity<ApiResponseBody<GameSalaPrivacidadeDto>> privacidade(@PathVariable String codigo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.privacidade(codigo)).getBody());
    }

    @PutMapping("/{codigo}/privacidade")
    public ResponseEntity<ApiResponseBody<GameSalaPrivacidadeDto>> alterarPrivacidade(@PathVariable String codigo, @RequestParam boolean privada) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.alterarPrivacidade(codigo, privada)).getBody());
    }

    @PostMapping("/{codigo}/convite")
    public ResponseEntity<ApiResponseBody<GameSalaPrivacidadeDto>> renovarConvite(@PathVariable String codigo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.renovarConvite(codigo)).getBody());
    }
    @GetMapping("/avisos-wilddraw")
    public ResponseEntity<ApiResponseBody<ObjectNode>> avisosWilddraw() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.consultarAvisosWilddraw()).getBody());
    }

    @PutMapping("/avisos-wilddraw")
    public ResponseEntity<ApiResponseBody<ObjectNode>> preferenciaAvisos(@RequestBody ObjectNode form) {
        if (!form.path("habilitado").isBoolean()) throw new EntradaInvalidaException("Preferência inválida.");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.preferenciaAvisosWilddraw(form.path("habilitado").asBoolean())).getBody());
    }

    @PostMapping("/{codigo}/avisos-wilddraw")
    public ResponseEntity<ApiResponseBody<ObjectNode>> convidarAviso(@PathVariable String codigo, @RequestBody ObjectNode form) {
        if (!form.path("destino").isTextual()) throw new EntradaInvalidaException("Código inválido.");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.convidarAvisoWilddraw(codigo, form.path("destino").asText())).getBody());
    }

    @PostMapping("/avisos-wilddraw/{id}/aceitar")
    public ResponseEntity<ApiResponseBody<ObjectNode>> aceitarAviso(@PathVariable String id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.aceitarAvisoWilddraw(id)).getBody());
    }

    @DeleteMapping("/avisos-wilddraw/{id}")
    public ResponseEntity<ApiResponseBody<ObjectNode>> dispensarAviso(@PathVariable String id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.dispensarAvisoWilddraw(id)).getBody());
    }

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

    @PostMapping(value = "/snes/restaurar", consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<ApiResponseBody<GameSalaDto>> criarSnesDeEstado(@RequestParam String jogo,
            @RequestParam String sha256, @RequestParam String motor,
            @RequestHeader(value = DISPOSITIVO_SNES, required = false) String dispositivo, HttpServletRequest request)
            throws IOException {
        final int limite = GameSalaService.MAX_ESTADO_INICIAL_SNES;
        if (request.getContentLengthLong() > limite) throw new EntradaInvalidaException("Save de SNES grande demais.");
        byte[] estado = request.getInputStream().readNBytes(limite + 1);
        if (estado.length > limite) throw new EntradaInvalidaException("Save de SNES grande demais.");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ok(service.criarSnesDeEstado(jogo, dispositivo, sha256, motor, estado)).getBody());
    }

    @GetMapping("/snes/{codigo}/estado-inicial")
    public ResponseEntity<ApiResponseBody<ObjectNode>> estadoInicialSnes(@PathVariable String codigo,
            @RequestHeader(value = DISPOSITIVO_SNES, required = false) String dispositivo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.estadoInicialSnes(codigo, dispositivo)).getBody());
    }

    @DeleteMapping("/snes/{codigo}")
    public ResponseEntity<ApiResponseBody<Void>> fecharSnes(@PathVariable String codigo,
            @RequestHeader(value = DISPOSITIVO_SNES, required = false) String dispositivo) {
        service.fecharSnes(codigo, dispositivo);
        return noContent();
    }

    @PostMapping("/snes/{codigo}/entrar")
    public ResponseEntity<ApiResponseBody<GameSalaDto>> entrarSnes(@PathVariable String codigo,
            @RequestHeader(value = DISPOSITIVO_SNES, required = false) String dispositivo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.entrarSnes(codigo, dispositivo)).getBody());
    }
}
