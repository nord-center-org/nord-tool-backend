package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.MapaMentalDto;
import br.com.nord_tool_backend.form.MapaMentalForm;
import br.com.nord_tool_backend.service.MapaMentalService;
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
@RequestMapping("/api/v1/nord-tool/mapas-mentais")
@Tag(name = "Mapas mentais", description = "Mapas mentais pessoais e o Fluxo de atividades da equipe")
public class MapaMentalWriteController implements BaseResponse {

    private final MapaMentalService service;

    @Operation(summary = "Cria um mapa (sem conteúdo, começa com o nó central)")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping
    public ResponseEntity<ApiResponseBody<MapaMentalDto>> criar(@Valid @RequestBody MapaMentalForm form) {
        return created(service.criar(form));
    }

    @Operation(summary = "Salva o título e o conteúdo (nrVersao obrigatória; 409 se mudou em outro lugar)")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponseBody<MapaMentalDto>> salvar(@PathVariable Long id, @Valid @RequestBody MapaMentalForm form) {
        return ok(service.salvar(id, form));
    }

    @Operation(summary = "Exclui um mapa")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponseBody<Void>> excluir(@PathVariable Long id) {
        service.excluir(id);
        return noContent();
    }
}
