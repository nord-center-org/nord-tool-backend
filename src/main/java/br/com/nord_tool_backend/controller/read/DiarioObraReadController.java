package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.ArquivoResponse;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.DiarioObraDto;
import br.com.nord_tool_backend.service.DiarioObraService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/diarios-obra")
@Tag(name = "Diário de obra", description = "Dias da obra com fotos, PDF do dia e período para o vídeo de evolução")
public class DiarioObraReadController implements BaseResponse {

    private final DiarioObraService service;

    @Operation(summary = "Dias da obra escolhida (mais novo primeiro), com a quantidade de fotos e a capa; q busca no resumo e nas legendas")
    @GetMapping
    public ResponseEntity<ApiResponseBody<List<DiarioObraDto>>> listar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) String q) {
        return ok(service.listar(de, ate, q));
    }

    @Operation(summary = "Dias do período com as fotos, em ordem cronológica (até 366 dias)")
    @GetMapping("/periodo")
    public ResponseEntity<ApiResponseBody<List<DiarioObraDto>>> periodo(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate) {
        return ok(service.periodo(de, ate));
    }

    @Operation(summary = "Um dia com as fotos e o histórico (abertura, fechamentos e reaberturas)")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponseBody<DiarioObraDto>> abrir(@PathVariable Long id) {
        return ok(service.abrir(id));
    }

    @Operation(summary = "Imagem da foto")
    @GetMapping("/fotos/{idFoto}/imagem")
    public ResponseEntity<byte[]> imagem(@PathVariable Long idFoto,
                                         @RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch) {
        return ArquivoResponse.imagem(service.baixarFoto(idFoto), ifNoneMatch);
    }

    @Operation(summary = "PDF do dia (gerado ao fechar)")
    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable Long id, @RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch) {
        return ArquivoResponse.pdf(service.baixarPdf(id), ifNoneMatch);
    }

    @Operation(summary = "PDF guardado numa linha do histórico do dia (versão anterior, depois de reabrir)")
    @GetMapping("/{id}/pdf/{idEvento}")
    public ResponseEntity<byte[]> pdfDoEvento(@PathVariable Long id, @PathVariable Long idEvento,
                                              @RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch) {
        return ArquivoResponse.pdf(service.baixarPdfDoEvento(id, idEvento), ifNoneMatch);
    }
}
