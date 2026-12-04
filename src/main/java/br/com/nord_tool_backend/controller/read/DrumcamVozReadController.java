package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.DrumcamVozSalaAbertaDto;
import br.com.nord_tool_backend.service.DrumcamVozService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/drumcam/voz")
public class DrumcamVozReadController implements BaseResponse {
    private final DrumcamVozService service;

    @GetMapping("/salas")
    public ResponseEntity<ApiResponseBody<List<DrumcamVozSalaAbertaDto>>> abertas() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.abertas()).getBody());
    }
}
