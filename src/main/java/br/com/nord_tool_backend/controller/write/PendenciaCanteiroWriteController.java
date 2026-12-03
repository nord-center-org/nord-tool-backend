package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.PendenciaCanteiroDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.service.PendenciaCanteiroService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/pendencias-canteiro")
@Tag(name = "Pendências de canteiro", description = "Mapeamento de pendências do canteiro da obra escolhida")
public class PendenciaCanteiroWriteController implements BaseResponse {

    private final PendenciaCanteiroService service;

    @Operation(summary = "Abre uma pendência com local, descrição e foto (JPEG/PNG até 5 MB)")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponseBody<PendenciaCanteiroDto>> criar(@RequestParam("local") String local,
            @RequestParam("descricao") String descricao, @RequestParam("foto") MultipartFile foto) {
        return created(service.criar(local, descricao, nome(foto), bytes(foto)));
    }

    @Operation(summary = "Registra a revisão do dia: CORRIGIDA (com foto do depois) ou NAO_CORRIGIDA")
    @PostMapping(value = "/{id}/revisoes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponseBody<PendenciaCanteiroDto>> revisar(@PathVariable Long id, @RequestParam("situacao") String situacao,
            @RequestParam(value = "observacao", required = false) String observacao,
            @RequestParam(value = "foto", required = false) MultipartFile foto) {
        return ok(service.revisar(id, situacao, observacao, nome(foto), bytes(foto)));
    }

    @Operation(summary = "Exclui a pendência e suas fotos")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponseBody<Void>> excluir(@PathVariable Long id) {
        service.excluir(id);
        return noContent();
    }

    private static String nome(MultipartFile f) {
        return f == null || f.getOriginalFilename() == null ? "foto.jpg" : f.getOriginalFilename();
    }

    private static byte[] bytes(MultipartFile f) {
        if (f == null || f.isEmpty()) return null;
        try {
            return f.getBytes();
        } catch (IOException ex) {
            throw new EntradaInvalidaException("Não foi possível ler a foto enviada", ex);
        }
    }
}
