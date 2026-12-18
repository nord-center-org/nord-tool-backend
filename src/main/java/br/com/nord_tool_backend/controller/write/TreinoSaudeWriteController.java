package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.DietaPratoDto;
import br.com.nord_tool_backend.dto.MedidaCorporalDto;
import br.com.nord_tool_backend.form.DietaPerfilForm;
import br.com.nord_tool_backend.form.DietaPratoForm;
import br.com.nord_tool_backend.form.MedidaCorporalForm;
import br.com.nord_tool_backend.service.TreinoSaudeService;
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
@RequestMapping("/api/v1/nord-tool/treinos")
@Tag(name = "Treinos", description = "Fichas de treino e sessões (dados do usuário logado)")
public class TreinoSaudeWriteController implements BaseResponse {

    private final TreinoSaudeService service;

    @Operation(summary = "Salva o perfil da calculadora de dieta")
    @PutMapping("/dieta/perfil")
    public ResponseEntity<ApiResponseBody<DietaPerfilForm>> salvarPerfil(@Valid @RequestBody DietaPerfilForm form) {
        return ok(service.salvarPerfil(form));
    }

    @Operation(summary = "Lança um prato no dia")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/dieta/pratos")
    public ResponseEntity<ApiResponseBody<DietaPratoDto>> criarPrato(@Valid @RequestBody DietaPratoForm form) {
        return created(service.criarPrato(form));
    }

    @Operation(summary = "Exclui um prato")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/dieta/pratos/{id}")
    public ResponseEntity<ApiResponseBody<Void>> excluirPrato(@PathVariable Long id) {
        service.excluirPrato(id);
        return noContent();
    }

    @Operation(summary = "Salva uma receita (nmPrato é o nome da receita)")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/dieta/receitas")
    public ResponseEntity<ApiResponseBody<DietaPratoDto>> criarReceita(@Valid @RequestBody DietaPratoForm form) {
        return created(service.criarReceita(form));
    }

    @Operation(summary = "Altera uma receita")
    @PutMapping("/dieta/receitas/{id}")
    public ResponseEntity<ApiResponseBody<DietaPratoDto>> alterarReceita(@PathVariable Long id, @Valid @RequestBody DietaPratoForm form) {
        return ok(service.alterarReceita(id, form));
    }

    @Operation(summary = "Exclui uma receita")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/dieta/receitas/{id}")
    public ResponseEntity<ApiResponseBody<Void>> excluirReceita(@PathVariable Long id) {
        service.excluirReceita(id);
        return noContent();
    }

    @Operation(summary = "Lança as medidas de um dia (substitui as do mesmo dia)")
    @PutMapping("/medidas")
    public ResponseEntity<ApiResponseBody<MedidaCorporalDto>> salvarMedida(@Valid @RequestBody MedidaCorporalForm form) {
        return ok(service.salvarMedida(form));
    }

    @Operation(summary = "Exclui um registro de medidas")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/medidas/{id}")
    public ResponseEntity<ApiResponseBody<Void>> excluirMedida(@PathVariable Long id) {
        service.excluirMedida(id);
        return noContent();
    }
}
