package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.service.GameBibliotecaService;
import br.com.nord_tool_backend.dto.GameCartuchoDto;
import br.com.nord_tool_backend.form.GameNomeCatalogoForm;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/games/biblioteca")
public class GameBibliotecaWriteController implements BaseResponse {
    private final GameBibliotecaService service;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponseBody<GameCartuchoDto>> enviar(
            @RequestParam("arquivo") MultipartFile arquivo,
            @RequestParam(defaultValue = "false") boolean distribuicaoConfirmada) {
        if (arquivo.getSize() > GameBibliotecaService.TAMANHO_MAXIMO)
            throw new EntradaInvalidaException("Cartucho maior que 8 MiB.");
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(ok(service.salvar(arquivo.getOriginalFilename(), arquivo.getBytes(), distribuicaoConfirmada)).getBody());
        } catch (IOException e) { throw new EntradaInvalidaException("Não foi possível ler o cartucho.", e); }
    }

    @PatchMapping("/{id}/nome")
    public ResponseEntity<ApiResponseBody<GameCartuchoDto>> renomear(@PathVariable UUID id,
                                                                    @Valid @RequestBody GameNomeCatalogoForm form) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.renomear(id, form.getNome())).getBody());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponseBody<Void>> remover(@PathVariable UUID id) {
        service.remover(id);
        return noContent();
    }
    @PutMapping(path = "/{id}/capa", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponseBody<GameCartuchoDto>> trocarCapa(
            @PathVariable UUID id, @RequestParam("imagem") MultipartFile imagem) {
        if (imagem.isEmpty() || imagem.getSize() > GameBibliotecaService.TAMANHO_MAXIMO_CAPA)
            throw new EntradaInvalidaException("Envie uma capa de até 256 KiB.");
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(ok(service.trocarCapa(id, imagem.getBytes())).getBody());
        } catch (IOException e) { throw new EntradaInvalidaException("Não foi possível ler a capa.", e); }
    }
}
