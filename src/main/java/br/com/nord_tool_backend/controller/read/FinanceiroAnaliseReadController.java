package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.FinanceiroResponse;
import br.com.nord_tool_backend.dto.FinanceiroAnaliseDto;
import br.com.nord_tool_backend.service.FinanceiroAnaliseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/financeiro/analise")
@Tag(name = "Financeiro", description = "Controle financeiro: análise do passado e gasto sugerido")
public class FinanceiroAnaliseReadController implements FinanceiroResponse {

    private final FinanceiroAnaliseService service;

    @Operation(summary = "Médias, tendência e gasto sugerido por categoria, pelos 6 meses antes da competência")
    @GetMapping("/{competencia}")
    public ResponseEntity<ApiResponseBody<FinanceiroAnaliseDto>> analisar(@PathVariable String competencia,
            @RequestParam(required = false) Long idPessoa, @RequestParam(required = false) BigDecimal pcReserva) {
        return ok(service.analisar(competencia, idPessoa, pcReserva));
    }
}
