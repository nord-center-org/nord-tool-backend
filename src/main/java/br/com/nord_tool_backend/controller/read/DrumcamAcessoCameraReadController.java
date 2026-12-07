package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.DrumcamAcessoCameraDto;
import br.com.nord_tool_backend.dto.DrumcamPreviaCameraDto;
import br.com.nord_tool_backend.service.DrumcamService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/drumcam/acessos-camera")
public class DrumcamAcessoCameraReadController implements BaseResponse {
    private final DrumcamService service;

    @GetMapping
    public ResponseEntity<ApiResponseBody<List<DrumcamAcessoCameraDto>>> listar() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.listarAcessos()).getBody());
    }

    @GetMapping("/{id}/previa")
    public ResponseEntity<ApiResponseBody<DrumcamPreviaCameraDto>> previa(@PathVariable String id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.previaCompartilhada(id)).getBody());
    }
}
