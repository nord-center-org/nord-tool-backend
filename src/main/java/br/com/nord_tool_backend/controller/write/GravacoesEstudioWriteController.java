package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.service.GravacoesEstudioService;
import br.com.nord_tool_backend.service.GravacoesEstudioService.Video;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;

@RestController
@RequestMapping("/api/v1/nord-tool/drumcam/gravacoes")
@RequiredArgsConstructor
public class GravacoesEstudioWriteController implements BaseResponse {
    private final GravacoesEstudioService service;

    @Getter
    @Setter
    public static final class Reserva {
        private String nome;
        private String origem;
        private String mime;
        private int tamanho;
        private long criadoEm;
        private Double duracao;
    }

    @PostMapping("/{id}")
    public ResponseEntity<ApiResponseBody<Video>> iniciar(@PathVariable String id, @RequestBody Reserva r) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.iniciar(
                id, r.nome, r.origem, r.mime, r.tamanho, r.criadoEm, r.duracao)).getBody());
    }

    @PutMapping(value = "/{id}/partes/{indice}", consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<Void> enviar(@PathVariable String id, @PathVariable int indice, HttpServletRequest req) throws IOException {
        if (req.getContentLengthLong() > GravacoesEstudioService.PARTE) throw new EntradaInvalidaException("Parte acima do limite.");
        byte[] bytes = req.getInputStream().readNBytes(GravacoesEstudioService.PARTE + 1);
        if (bytes.length > GravacoesEstudioService.PARTE) throw new EntradaInvalidaException("Parte acima do limite.");
        service.enviar(id, indice, bytes);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> apagar(@PathVariable String id) {
        service.apagar(id);
        return ResponseEntity.noContent().build();
    }
}
