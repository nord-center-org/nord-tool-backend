package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.ConfiguracaoControleChavesDto;
import br.com.nord_tool_backend.dto.RetiradaControleChavesDto;
import br.com.nord_tool_backend.form.CancelamentoControleChavesForm;
import br.com.nord_tool_backend.form.ConfiguracaoControleChavesForm;
import br.com.nord_tool_backend.form.NovaRetiradaControleChavesForm;
import br.com.nord_tool_backend.form.NovaRetiradaLoteControleChavesForm;
import br.com.nord_tool_backend.form.RecebimentoControleChavesForm;
import br.com.nord_tool_backend.form.RecebimentoLoteControleChavesForm;
import br.com.nord_tool_backend.service.ControleChavesService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/controleChaves")
@Tag(name = "Controle de Chaves", description = "Endpoints para registrar retiradas e recebimentos de chaves")
public class ControleChavesWriteController implements BaseResponse {

    private final ControleChavesService controleChavesService;

    @Operation(summary = "Registrar nova retirada de chave")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/retiradas")
    public ResponseEntity<ApiResponseBody<RetiradaControleChavesDto>> criarRetirada(
            @Valid @RequestBody NovaRetiradaControleChavesForm novaRetiradaControleChavesForm) {
        return created(controleChavesService.criarRetirada(novaRetiradaControleChavesForm));
    }

    @Operation(summary = "Registrar recebimento de chave")
    @PatchMapping("/retiradas/{id}/recebimento")
    public ResponseEntity<ApiResponseBody<RetiradaControleChavesDto>> receberRetirada(
            @PathVariable("id") Long idRequisicao,
            @Valid @RequestBody(required = false) RecebimentoControleChavesForm recebimentoControleChavesForm) {
        return ok(controleChavesService.receberRetirada(idRequisicao, recebimentoControleChavesForm));
    }

    @Operation(summary = "Registrar várias chaves para a mesma pessoa de uma vez")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/retiradas/lote")
    public ResponseEntity<ApiResponseBody<List<RetiradaControleChavesDto>>> criarRetiradaLote(
            @Valid @RequestBody NovaRetiradaLoteControleChavesForm form) {
        return created(controleChavesService.criarRetiradaLote(form));
    }

    @Operation(summary = "Registrar a devolução de várias retiradas de uma vez")
    @PatchMapping("/retiradas/recebimento")
    public ResponseEntity<ApiResponseBody<List<RetiradaControleChavesDto>>> receberRetiradaLote(
            @Valid @RequestBody RecebimentoLoteControleChavesForm form) {
        return ok(controleChavesService.receberRetiradaLote(form));
    }

    @Operation(summary = "Cancelar uma retirada lançada errado (administrador do módulo)")
    @PatchMapping("/retiradas/{id}/cancelamento")
    public ResponseEntity<ApiResponseBody<RetiradaControleChavesDto>> cancelarRetirada(
            @PathVariable("id") Long idRequisicao,
            @Valid @RequestBody CancelamentoControleChavesForm form) {
        return ok(controleChavesService.cancelarRetirada(idRequisicao, form));
    }

    @Operation(summary = "Definir os cargos que podem liberar chaves (vazio = todos)")
    @PutMapping("/configuracao")
    public ResponseEntity<ApiResponseBody<ConfiguracaoControleChavesDto>> salvarConfiguracao(
            @Valid @RequestBody ConfiguracaoControleChavesForm form) {
        return ok(controleChavesService.salvarConfiguracao(form));
    }
}
