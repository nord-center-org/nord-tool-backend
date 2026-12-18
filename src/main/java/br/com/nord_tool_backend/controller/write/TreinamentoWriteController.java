package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.TreinamentoDto;
import br.com.nord_tool_backend.form.TreinamentoImportacaoForm;
import br.com.nord_tool_backend.form.TreinamentoModeloForm;
import br.com.nord_tool_backend.service.TreinamentoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/treinamentos")
@Tag(name = "Treinamentos", description = "Controle de treinamentos (TRC) da obra escolhida")
public class TreinamentoWriteController implements BaseResponse {

    private final TreinamentoService service;

    @Operation(summary = "Cria um modelo de importação (cabeçalho e destino de cada coluna)")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/modelos")
    public ResponseEntity<ApiResponseBody<TreinamentoDto.Modelo>> criarModelo(@Valid @RequestBody TreinamentoModeloForm form) {
        return created(service.salvarModelo(null, form));
    }

    @Operation(summary = "Altera o modelo de importação")
    @PutMapping("/modelos/{id}")
    public ResponseEntity<ApiResponseBody<TreinamentoDto.Modelo>> alterarModelo(@PathVariable Long id, @Valid @RequestBody TreinamentoModeloForm form) {
        return ok(service.salvarModelo(id, form));
    }

    @Operation(summary = "Exclui o modelo de importação")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/modelos/{id}")
    public ResponseEntity<ApiResponseBody<Void>> excluirModelo(@PathVariable Long id) {
        service.excluirModelo(id);
        return noContent();
    }

    @Operation(summary = "Importa as linhas (simular=true faz só a prévia: novos, atualizados, erros e duplicados)")
    @PostMapping("/importar")
    public ResponseEntity<ApiResponseBody<TreinamentoDto.Importacao>> importar(@Valid @RequestBody TreinamentoImportacaoForm form) {
        return ok(service.importar(form));
    }

    @Operation(summary = "Exclui um registro de treinamento")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/registros/{id}")
    public ResponseEntity<ApiResponseBody<Void>> excluirRegistro(@PathVariable Long id) {
        service.excluirRegistro(id);
        return noContent();
    }
}
