package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.FinanceiroResponse;
import br.com.nord_tool_backend.dto.FinanceiroRecorrenteSugeridoDto;
import br.com.nord_tool_backend.service.FinanceiroRecorrenteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/financeiro/recorrencias/sugeridas")
@Tag(name = "Financeiro", description = "Controle financeiro: recorrentes encontrados nos lançamentos")
public class FinanceiroRecorrenteReadController implements FinanceiroResponse {

    private final FinanceiroRecorrenteService service;

    @Operation(summary = "Entradas e saídas que se repetem em 3 dos últimos 6 meses e ainda não são recorrência")
    @GetMapping
    public ResponseEntity<ApiResponseBody<List<FinanceiroRecorrenteSugeridoDto>>> sugeridos(@RequestParam(required = false) Long idPessoa) {
        return ok(service.sugeridos(idPessoa));
    }
}
