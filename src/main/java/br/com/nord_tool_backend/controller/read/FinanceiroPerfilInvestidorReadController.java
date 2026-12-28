package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.FinanceiroResponse;
import br.com.nord_tool_backend.dto.FinanceiroPerfilInvestidorDto;
import br.com.nord_tool_backend.dto.FinanceiroPerguntaPerfilDto;
import br.com.nord_tool_backend.service.FinanceiroPerfilInvestidorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/financeiro/perfil-investidor")
@Tag(name = "Financeiro", description = "Controle financeiro: perfil de investidor")
public class FinanceiroPerfilInvestidorReadController implements FinanceiroResponse {

    private final FinanceiroPerfilInvestidorService service;

    @Operation(summary = "Perfil de investidor do dono, ou vazio enquanto não respondeu")
    @GetMapping
    public ResponseEntity<ApiResponseBody<FinanceiroPerfilInvestidorDto>> obter() {
        return ok(service.obter().orElse(null));
    }

    @Operation(summary = "Perguntas e opções do questionário de perfil")
    @GetMapping("/questionario")
    public ResponseEntity<ApiResponseBody<List<FinanceiroPerguntaPerfilDto>>> questionario() {
        return ok(service.questionario());
    }
}
