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
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/games/telemetria")
public class GameTelemetriaWriteController implements BaseResponse {
    private final GameTelemetriaService service;

    // Não repasse exceções de parsing de relatos à rotina genérica de log de debug:
    // o texto inválido pode conter dados não previstos pelo contrato.
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponseBody<Void>> relatoIlegivel() {
        return ResponseEntity.badRequest().cacheControl(CacheControl.noStore())
                .body(ApiResponseBody.erro(br.com.nord_tool_backend.controller.response.NordHttpEnum.HTTP_400,
                        "ENTRADA_INVALIDA", "Relato inválido."));
    }

    @PostMapping
    @Operation(summary = "Recebe relato agregado enviado voluntariamente")
    public ResponseEntity<ApiResponseBody<Void>> receber(@Valid @RequestBody GameTelemetriaForm form) {
        service.receber(form);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok((Void) null).getBody());
    }
}
