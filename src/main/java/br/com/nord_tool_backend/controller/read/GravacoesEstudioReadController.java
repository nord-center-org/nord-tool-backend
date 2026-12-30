package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.service.GravacoesEstudioService;
import br.com.nord_tool_backend.service.GravacoesEstudioService.Video;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
@RequestMapping("/api/v1/nord-tool/drumcam/gravacoes")
@RequiredArgsConstructor
public class GravacoesEstudioReadController implements BaseResponse {
    private final GravacoesEstudioService service;

    @GetMapping
    public ResponseEntity<ApiResponseBody<List<Video>>> listar() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.listar()).getBody());
    }

    @GetMapping(value = "/{id}/partes/{indice}", produces = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<byte[]> baixar(@PathVariable String id, @PathVariable int indice) {
        byte[] bytes = service.baixar(id, indice);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentLength(bytes.length)
                .contentType(MediaType.APPLICATION_OCTET_STREAM).body(bytes);
    }
}
