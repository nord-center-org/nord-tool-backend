package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.FinanceiroResponse;
import br.com.nord_tool_backend.dto.FinanceiroAporteDto;
import br.com.nord_tool_backend.service.FinanceiroAporteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/financeiro/investimentos/aporte")
@Tag(name = "Financeiro", description = "Controle financeiro: indicador de aporte da carteira")
public class FinanceiroAporteReadController implements FinanceiroResponse {

    private final FinanceiroAporteService service;

    @Operation(summary = "Nota de aporte de 0 a 100 por ativo (alocação-alvo, desconto contra a média de 52 semanas e "
            + "dividend yield de 12 meses) e o destaque. Só análise: nada é comprado ou vendido")
    @GetMapping
    public ResponseEntity<ApiResponseBody<FinanceiroAporteDto>> aporte(@RequestParam(required = false) Long idPessoa,
            @RequestParam(required = false) String alvos, @RequestParam(required = false) String pesos) {
        return ok(service.aporte(idPessoa, alvos, pesos));
    }
}
