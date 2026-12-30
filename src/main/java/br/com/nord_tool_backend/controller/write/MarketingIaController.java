package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.form.MarketingIaForm;
import br.com.nord_tool_backend.service.MarketingIaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/marketing/ia")
@Tag(name = "Marketing", description = "Estúdio IA: imagens e vídeos curtos no ComfyUI com os workflows do Open Higgsfield")
public class MarketingIaController implements BaseResponse {
    private final MarketingIaService service;

    @Operation(summary = "Se o Estúdio IA está ligado e os modelos, com a licença de uso comercial de cada um")
    @GetMapping
    public ResponseEntity<ApiResponseBody<MarketingIaService.Estudio>> estudio() {
        return ok(service.estudio());
    }

    @Operation(summary = "Gerações da pessoa (as mais recentes primeiro), com o estado atualizado")
    @GetMapping("/geracoes")
    public ResponseEntity<ApiResponseBody<List<MarketingIaService.Geracao>>> geracoes() {
        return ok(service.geracoes());
    }

    @Operation(summary = "Põe uma imagem ou um vídeo curto na fila do ComfyUI")
    @PostMapping("/geracoes")
    public ResponseEntity<ApiResponseBody<MarketingIaService.Geracao>> gerar(@Valid @RequestBody MarketingIaForm form) {
        return created(service.gerar(form));
    }

    @Operation(summary = "Baixa um arquivo gerado")
    @GetMapping("/geracoes/{id}/arquivos/{indice}")
    public ResponseEntity<byte[]> arquivo(@PathVariable String id, @PathVariable int indice) {
        MarketingIaService.Arquivo a = service.arquivo(id, indice);
        byte[] dados = a.dados();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Disposition", "attachment; filename=\"" + a.nome() + "\"")
                .contentType(MediaType.valueOf(a.tipo()))
                .contentLength(dados.length)
                .body(dados);
    }
}
