package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.LoteCeramicaDto;
import br.com.nord_tool_backend.form.LoteCeramicaForm;
import br.com.nord_tool_backend.service.LoteCeramicaService;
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
@RequestMapping("/api/v1/nord-tool/lotes-ceramica")
@Tag(name = "Lote de cerâmica", description = "Controle de lotes de cerâmica da obra")
public class LoteCeramicaWriteController implements BaseResponse {

    private final LoteCeramicaService service;

    @Operation(summary = "Cadastra um lote na obra escolhida")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping
    public ResponseEntity<ApiResponseBody<LoteCeramicaDto>> criar(@Valid @RequestBody LoteCeramicaForm form) {
        return created(service.criar(form));
    }

    @Operation(summary = "Altera um lote da obra escolhida")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponseBody<LoteCeramicaDto>> alterar(@PathVariable Long id, @Valid @RequestBody LoteCeramicaForm form) {
        return ok(service.alterar(id, form));
    }

    @Operation(summary = "Exclui um lote da obra escolhida")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponseBody<Void>> excluir(@PathVariable Long id) {
        service.excluir(id);
        return noContent();
    }
}
