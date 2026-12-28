package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.FinanceiroResponse;
import br.com.nord_tool_backend.dto.FinanceiroProspeccaoDto;
import br.com.nord_tool_backend.service.FinanceiroProspeccaoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/financeiro/prospeccao")
@Tag(name = "Financeiro", description = "Controle financeiro: prospecção de investimentos pelo perfil")
public class FinanceiroProspeccaoReadController implements FinanceiroResponse {

    private final FinanceiroProspeccaoService service;

    @Operation(summary = "Rendimento líquido no prazo de Tesouro Selic, IPCA+, Prefixado, CDB e LCI/LCA, filtrado pelo perfil. "
            + "Fontes gratuitas: Tesouro Direto e séries do Banco Central. Só análise, nada é aplicado")
    @GetMapping
    public ResponseEntity<ApiResponseBody<FinanceiroProspeccaoDto>> prospectar(@RequestParam(required = false) BigDecimal valor,
            @RequestParam(required = false) Integer anos, @RequestParam(required = false) BigDecimal pcCdb,
            @RequestParam(required = false) BigDecimal pcLci) {
        return ok(service.prospectar(valor, anos, pcCdb, pcLci));
    }
}
