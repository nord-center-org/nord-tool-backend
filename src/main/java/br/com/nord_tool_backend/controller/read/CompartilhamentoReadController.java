package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.AcessoArquivoDto;
import br.com.nord_tool_backend.dto.AlvosCompartilhamentoDto;
import br.com.nord_tool_backend.dto.CompartilhamentoHistoricoDto;
import br.com.nord_tool_backend.service.CompartilhamentoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/compartilhamentos")
@Tag(name = "Compartilhamento", description = "Compartilhar arquivos com pessoas, equipes e obras (Ver ou Editar)")
public class CompartilhamentoReadController implements BaseResponse {

    private final CompartilhamentoService service;

    @Operation(summary = "Com quem dá para compartilhar: pessoas, equipes e obras de quem compartilha")
    @GetMapping("/alvos")
    public ResponseEntity<ApiResponseBody<AlvosCompartilhamentoDto>> alvos(@RequestParam(value = "recurso", required = false) String recurso) {
        return ok(service.alvos(recurso));
    }

    @Operation(summary = "Quem tem acesso: o dono, as pessoas, equipes e obras, e o meu nível")
    @GetMapping("/{recurso}/{id}")
    public ResponseEntity<ApiResponseBody<AcessoArquivoDto>> acessos(@PathVariable String recurso, @PathVariable Long id) {
        return ok(service.acessos(recurso, id));
    }

    @Operation(summary = "Histórico das mudanças de acesso (dono ou administrador)")
    @GetMapping("/{recurso}/{id}/historico")
    public ResponseEntity<ApiResponseBody<List<CompartilhamentoHistoricoDto>>> historico(@PathVariable String recurso, @PathVariable Long id) {
        return ok(service.historico(recurso, id));
    }
}
