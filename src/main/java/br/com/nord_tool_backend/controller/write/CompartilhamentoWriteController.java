package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.AcessoArquivoDto;
import br.com.nord_tool_backend.form.ArquivoCompartilhamentoForm;
import br.com.nord_tool_backend.service.CompartilhamentoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/compartilhamentos")
@Tag(name = "Compartilhamento", description = "Compartilhar arquivos com pessoas, equipes e obras (Ver ou Editar)")
public class CompartilhamentoWriteController implements BaseResponse {

    private final CompartilhamentoService service;

    @Operation(summary = "Dá ou muda o acesso de uma pessoa, equipe ou obra (só o dono)")
    @PutMapping("/{recurso}/{id}")
    public ResponseEntity<ApiResponseBody<AcessoArquivoDto>> definir(@PathVariable String recurso, @PathVariable Long id,
                                                                     @Valid @RequestBody ArquivoCompartilhamentoForm form) {
        return ok(service.definir(recurso, id, form));
    }

    @Operation(summary = "Tira o acesso (dono ou administrador do módulo)")
    @DeleteMapping("/{recurso}/{id}/{alcance}/{idAlvo}")
    public ResponseEntity<ApiResponseBody<AcessoArquivoDto>> remover(@PathVariable String recurso, @PathVariable Long id,
                                                                     @PathVariable String alcance, @PathVariable Long idAlvo) {
        return ok(service.remover(recurso, id, alcance, idAlvo));
    }
}
