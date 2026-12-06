package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.service.GameBibliotecaService;
import br.com.nord_tool_backend.dto.GameCartuchoDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/games/biblioteca")
public class GameBibliotecaReadController implements BaseResponse {
    private final GameBibliotecaService service;

    @GetMapping
    public ResponseEntity<ApiResponseBody<List<GameCartuchoDto>>> listar() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.listar()).getBody());
    }

    @GetMapping("/{id}/arquivo")
    public ResponseEntity<byte[]> abrir(@PathVariable UUID id) {
        byte[] bytes = service.abrir(id);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(bytes.length).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment")
                .header("X-Content-Type-Options", "nosniff").body(bytes);
    }

    @GetMapping("/{id}/capa")
    public ResponseEntity<byte[]> capa(@PathVariable UUID id) {
        byte[] bytes = service.capa(id);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG)
                .contentLength(bytes.length).cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff").body(bytes);
    }
}
