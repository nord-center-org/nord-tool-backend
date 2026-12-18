package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.DrumcamAcessoCameraDto;
import br.com.nord_tool_backend.form.DrumcamAcessoCameraForm;
import br.com.nord_tool_backend.service.DrumcamService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/drumcam/acessos-camera")
public class DrumcamAcessoCameraWriteController implements BaseResponse {
    private final DrumcamService service;

    @PostMapping
    public ResponseEntity<ApiResponseBody<DrumcamAcessoCameraDto>> liberar(@Valid @RequestBody DrumcamAcessoCameraForm form) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ok(service.liberarCamera(form.getCamera(), form.getEmail(), form.getMinutos(), form.isTodos())).getBody());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponseBody<Void>> revogar(@PathVariable String id) {
        service.revogarAcessoCamera(id);
        return ResponseEntity.noContent().build();
    }
}
