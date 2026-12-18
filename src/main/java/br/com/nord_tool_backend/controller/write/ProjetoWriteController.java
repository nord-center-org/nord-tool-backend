package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.ProjetoDto;
import br.com.nord_tool_backend.form.ProjetoEntregaForm;
import br.com.nord_tool_backend.service.ProjetoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/projetos")
@Tag(name = "Projetos", description = "Controle de projetos: entregas de folhas da obra escolhida")
public class ProjetoWriteController implements BaseResponse {

    private final ProjetoService service;

    @Operation(summary = "Registra a entrega de uma folha para uma pessoa ativa do TRC")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/entregas")
    public ResponseEntity<ApiResponseBody<ProjetoDto.Entrega>> registrar(@Valid @RequestBody ProjetoEntregaForm form) {
        return created(service.registrar(form));
    }

    @Operation(summary = "Exclui uma entrega lançada por engano")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/entregas/{id}")
    public ResponseEntity<ApiResponseBody<Void>> excluir(@PathVariable Long id) {
        service.excluir(id);
        return noContent();
    }
}
