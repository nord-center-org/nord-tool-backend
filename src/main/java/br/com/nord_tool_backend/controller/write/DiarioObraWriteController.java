package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.DiarioObraDto;
import br.com.nord_tool_backend.dto.DiarioObraFotoDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.form.DiarioObraForm;
import br.com.nord_tool_backend.form.DiarioObraFotoForm;
import br.com.nord_tool_backend.form.DiarioObraOrdemForm;
import br.com.nord_tool_backend.form.DiarioObraReaberturaForm;
import br.com.nord_tool_backend.service.DiarioObraService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/diarios-obra")
@Tag(name = "Diário de obra", description = "Dias da obra com fotos, PDF do dia e período para o vídeo de evolução")
public class DiarioObraWriteController implements BaseResponse {

    private final DiarioObraService service;

    @Operation(summary = "Abre o dia (dtDia; sem data, hoje). Se já existe, devolve o mesmo dia")
    @PostMapping
    public ResponseEntity<ApiResponseBody<DiarioObraDto>> abrirDia(@RequestBody DiarioObraForm form) {
        return ok(service.abrirDia(form));
    }

    @Operation(summary = "Altera o resumo do dia (só com o dia aberto)")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponseBody<DiarioObraDto>> alterarResumo(@PathVariable Long id, @RequestBody DiarioObraForm form) {
        return ok(service.alterarResumo(id, form));
    }

    @Operation(summary = "Adiciona uma foto JPEG/PNG ao dia (até 40 por dia)")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping(value = "/{id}/fotos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponseBody<DiarioObraFotoDto>> adicionarFoto(@PathVariable Long id, @RequestParam("arquivo") MultipartFile arquivo,
                                                                           @RequestParam(value = "txLegenda", required = false) String txLegenda) {
        String nome = arquivo.getOriginalFilename() == null ? "foto.jpg" : arquivo.getOriginalFilename();
        return created(service.adicionarFoto(id, nome, bytes(arquivo), txLegenda));
    }

    @Operation(summary = "Altera a legenda ou a posição da foto")
    @PutMapping("/fotos/{idFoto}")
    public ResponseEntity<ApiResponseBody<DiarioObraFotoDto>> alterarFoto(@PathVariable Long idFoto, @RequestBody DiarioObraFotoForm form) {
        return ok(service.alterarFoto(idFoto, form));
    }

    @Operation(summary = "Muda a ordem das fotos do dia aberto: ids de todas as fotos, da primeira à última (renumera de 1 a N)")
    @PutMapping("/{id}/fotos/ordem")
    public ResponseEntity<ApiResponseBody<DiarioObraDto>> ordenarFotos(@PathVariable Long id, @RequestBody DiarioObraOrdemForm form) {
        return ok(service.ordenarFotos(id, form));
    }

    @Operation(summary = "Apaga a foto (só com o dia aberto)")
    @DeleteMapping("/fotos/{idFoto}")
    public ResponseEntity<ApiResponseBody<Void>> excluirFoto(@PathVariable Long idFoto) {
        service.excluirFoto(idFoto);
        return noContent();
    }

    @Operation(summary = "Fecha o dia guardando o PDF gerado na tela")
    @PostMapping(value = "/{id}/fechar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponseBody<DiarioObraDto>> fechar(@PathVariable Long id, @RequestParam("arquivo") MultipartFile arquivo) {
        String nome = arquivo.getOriginalFilename() == null ? "diario.pdf" : arquivo.getOriginalFilename();
        return ok(service.fechar(id, nome, bytes(arquivo)));
    }

    @Operation(summary = "Reabre um dia fechado (ADMIN do diário) com o motivo (txMotivo); o PDF atual fica guardado no histórico")
    @PostMapping("/{id}/reabrir")
    public ResponseEntity<ApiResponseBody<DiarioObraDto>> reabrir(@PathVariable Long id,
                                                                @RequestBody(required = false) DiarioObraReaberturaForm form) {
        return ok(service.reabrir(id, form));
    }

    @Operation(summary = "Apaga um dia aberto (quem criou ou ADMIN)")
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponseBody<Void>> excluir(@PathVariable Long id) {
        service.excluir(id);
        return noContent();
    }

    private static byte[] bytes(MultipartFile arquivo) {
        try {
            return arquivo.getBytes();
        } catch (IOException ex) {
            throw new EntradaInvalidaException("Não foi possível ler o arquivo enviado", ex);
        }
    }
}
