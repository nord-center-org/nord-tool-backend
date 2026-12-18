package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.DrumcamVozSalaDto;
import br.com.nord_tool_backend.form.DrumcamVozForm;
import br.com.nord_tool_backend.service.DrumcamVozService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/drumcam/voz")
@Tag(name = "Drumcam", description = "Sala de Voz do Estúdio Drumcam")
public class DrumcamVozWriteController implements BaseResponse {

    private final DrumcamVozService service;

    @Operation(summary = "Cria uma Sala de Voz e devolve o código e o bilhete para entrar nela")
    @PostMapping("/salas")
    public ResponseEntity<ApiResponseBody<DrumcamVozSalaDto>> criar(@Valid @RequestBody DrumcamVozForm form) {
        return ok(service.criar(form.getNome(), form.getTituloSala(), Boolean.TRUE.equals(form.getListada())));
    }

    @Operation(summary = "Entra numa Sala de Voz pelo código (ou volta a ela com o mesmo participante)")
    @PostMapping("/salas/{codigo}/entrar")
    public ResponseEntity<ApiResponseBody<DrumcamVozSalaDto>> entrar(
        @PathVariable @Pattern(regexp = "^[A-Za-z0-9-]{1,12}$", message = "Código inválido") String codigo,
        @Valid @RequestBody DrumcamVozForm form) {
        return ok(service.entrar(codigo, form.getNome(), form.getRetomar()));
    }
}
