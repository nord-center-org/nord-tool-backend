package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.FvDto;
import br.com.nord_tool_backend.form.FvConfigForm;
import br.com.nord_tool_backend.form.FvIniciosForm;
import br.com.nord_tool_backend.form.FvRegistroForm;
import br.com.nord_tool_backend.form.FvStatusLoteForm;
import br.com.nord_tool_backend.service.FvService;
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
@RequestMapping("/api/v1/nord-tool/fvs")
@Tag(name = "FVs", description = "Controle de FVs por ciclo da Escadinha (obra escolhida)")
public class FvWriteController implements BaseResponse {

    private final FvService service;

    @Operation(summary = "Define as FVs que o ciclo exige (vale para os próximos inícios)")
    @PutMapping("/config/{ciclo}")
    public ResponseEntity<ApiResponseBody<FvDto.ConfigCiclo>> configurar(@PathVariable String ciclo, @Valid @RequestBody FvConfigForm form) {
        return ok(service.configurar(ciclo, form));
    }

    @Operation(summary = "Registra ciclos iniciados na Escadinha e cria as FVs pendentes de cada um (só na primeira vez)")
    @PostMapping("/inicios")
    public ResponseEntity<ApiResponseBody<FvDto.Inicios>> inicios(@Valid @RequestBody FvIniciosForm form) {
        return ok(service.registrarInicios(form));
    }

    @Operation(summary = "Cadastra uma FV à mão")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/registros")
    public ResponseEntity<ApiResponseBody<FvDto.Registro>> cadastrar(@Valid @RequestBody FvRegistroForm form) {
        return created(service.cadastrar(form));
    }

    @Operation(summary = "Mesmo status para várias FVs (as sem link só aceitam Cancelada); devolve quais passaram e quais não")
    @PutMapping("/registros/status")
    public ResponseEntity<ApiResponseBody<FvDto.StatusEmLote>> alterarStatus(@Valid @RequestBody FvStatusLoteForm form) {
        return ok(service.alterarStatus(form));
    }

    @Operation(summary = "Abre a reinspeção de uma FV reprovada (nova FV pendente ligada à original)")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/registros/{id}/reinspecao")
    public ResponseEntity<ApiResponseBody<FvDto.Registro>> abrirReinspecao(@PathVariable Long id) {
        return created(service.abrirReinspecao(id));
    }

    @Operation(summary = "Atualiza nome, link do Snag e status da FV (cancelar pede o motivo)")
    @PutMapping("/registros/{id}")
    public ResponseEntity<ApiResponseBody<FvDto.Registro>> alterar(@PathVariable Long id, @Valid @RequestBody FvRegistroForm form) {
        return ok(service.alterar(id, form));
    }

    @Operation(summary = "Exclui a FV (as automáticas só o ADMIN do módulo; os demais cancelam)")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/registros/{id}")
    public ResponseEntity<ApiResponseBody<Void>> excluir(@PathVariable Long id) {
        service.excluir(id);
        return noContent();
    }
}
