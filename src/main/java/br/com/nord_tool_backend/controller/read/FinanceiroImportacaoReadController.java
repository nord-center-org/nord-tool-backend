package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.FinanceiroResponse;
import br.com.nord_tool_backend.dto.FinanceiroImportacaoDto;
import br.com.nord_tool_backend.dto.FinanceiroSugestaoCategoriaDto;
import br.com.nord_tool_backend.service.FinanceiroImportacaoService;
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
@RequestMapping("/api/v1/nord-tool/financeiro/importacoes")
@Tag(name = "Financeiro", description = "Controle financeiro: importação de extrato")
public class FinanceiroImportacaoReadController implements FinanceiroResponse {

    private final FinanceiroImportacaoService service;

    @Operation(summary = "As 50 importações de extrato mais recentes, com as contagens")
    @GetMapping
    public ResponseEntity<ApiResponseBody<List<FinanceiroImportacaoDto>>> listar() {
        return ok(service.listar());
    }

    @Operation(summary = "Importados ainda em \"A classificar\", agrupados pela descrição, para ensinar a categoria")
    @GetMapping("/categorias")
    public ResponseEntity<ApiResponseBody<List<FinanceiroSugestaoCategoriaDto>>> sugestoes() {
        return ok(service.sugestoesDeCategoria());
    }
}
