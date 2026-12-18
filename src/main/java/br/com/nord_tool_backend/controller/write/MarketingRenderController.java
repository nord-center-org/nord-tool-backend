package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.form.MarketingRenderForm;
import br.com.nord_tool_backend.service.MarketingRenderService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.Valid;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@RestController
@RequestMapping("/api/v1/nord-tool/marketing/renderizacoes")
@ConditionalOnProperty(name = "nord.marketing.render.habilitado", havingValue = "true")
@RequiredArgsConstructor
public class MarketingRenderController implements BaseResponse {
    private final MarketingRenderService spool;

    @GetMapping
    public ResponseEntity<ApiResponseBody<List<MarketingRenderService.Trabalho>>> listar() throws IOException {
        return ok(spool.listar());
    }

    @PostMapping
    public ResponseEntity<ApiResponseBody<MarketingRenderService.Trabalho>> criar(@Valid @RequestBody MarketingRenderForm form)
            throws IOException {
        return created(spool.criar(form));
    }

    @GetMapping("/{id}/{arquivo:.+}")
    public ResponseEntity<Resource> artefato(@PathVariable String id, @PathVariable String arquivo) throws IOException {
        Path caminho = spool.artefato(id, arquivo);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Disposition", "attachment; filename=\"" + arquivo + "\"")
                .contentType("imagem.png".equals(arquivo) ? MediaType.IMAGE_PNG : MediaType.valueOf("video/mp4"))
                .contentLength(Files.size(caminho))
                .body(new FileSystemResource(caminho));
    }
}
