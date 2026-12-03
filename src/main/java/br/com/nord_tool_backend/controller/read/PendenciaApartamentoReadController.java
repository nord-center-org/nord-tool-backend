package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.ArquivoResponse;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.PendenciaApartamentoDto;
import br.com.nord_tool_backend.service.PendenciaApartamentoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/pendencias-apartamento")
@Tag(name = "Pendências por apartamento", description = "Atividades da Escadinha marcadas em cada apartamento")
public class PendenciaApartamentoReadController implements BaseResponse {

    private final PendenciaApartamentoService service;

    @Operation(summary = "Pendências abertas e atividades concluídas por apartamento da obra escolhida")
    @GetMapping("/resumo")
    public ResponseEntity<ApiResponseBody<List<PendenciaApartamentoDto.Resumo>>> resumo() {
        return ok(service.resumo());
    }

    @Operation(summary = "Histórico de marcações do apartamento (mais recentes primeiro)")
    @GetMapping
    public ResponseEntity<ApiResponseBody<List<PendenciaApartamentoDto>>> registros(@RequestParam("apartamento") Long idApartamento) {
        return ok(service.registros(idApartamento));
    }

    @Operation(summary = "Foto de uma marcação")
    @GetMapping("/fotos/{idRegistro}")
    public ResponseEntity<byte[]> foto(@PathVariable Long idRegistro, @RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch) {
        return ArquivoResponse.imagem(service.foto(idRegistro), ifNoneMatch);
    }
}
