package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.form.GameTelemetriaForm;
import br.com.nord_tool_backend.service.GameTelemetriaService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/games/telemetria")
public class GameTelemetriaWriteController implements BaseResponse {
    private final GameTelemetriaService service;

    @PostMapping
    @Operation(summary = "Recebe relato agregado enviado voluntariamente")
    public ResponseEntity<ApiResponseBody<Void>> receber(@Valid @RequestBody GameTelemetriaForm form) {
        service.receber(form);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok((Void) null).getBody());
    }
}
