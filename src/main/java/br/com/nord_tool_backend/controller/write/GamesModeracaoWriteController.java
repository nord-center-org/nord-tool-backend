package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.form.GamesDecisaoRecursoForm;
import br.com.nord_tool_backend.form.GamesDenunciaForm;
import br.com.nord_tool_backend.form.GamesRecursoForm;
import br.com.nord_tool_backend.form.GamesRevisaoForm;
import br.com.nord_tool_backend.service.GamesModeracaoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/games/moderacao")
@Tag(name = "Games", description = "Moderação das salas de jogo e de voz (SPEC-37 E04)")
public class GamesModeracaoWriteController implements BaseResponse {
    private final GamesModeracaoService service;

    @Operation(summary = "Denuncia alguém de uma sala de jogo ou de voz")
    @PostMapping("/denuncias")
    public ResponseEntity<ApiResponseBody<Void>> denunciar(@Valid @RequestBody GamesDenunciaForm form) {
        service.denunciar(form);
        return noContent();
    }

    @Operation(summary = "Revisa uma denúncia; se procede, pode banir por até 30 dias")
    @PostMapping("/denuncias/{id}/revisao")
    public ResponseEntity<ApiResponseBody<Void>> revisar(@PathVariable Long id, @Valid @RequestBody GamesRevisaoForm form) {
        service.revisar(id, form);
        return noContent();
    }

    @Operation(summary = "Revoga um banimento vigente")
    @PostMapping("/banimentos/{id}/revogar")
    public ResponseEntity<ApiResponseBody<Void>> revogar(@PathVariable Long id) {
        service.revogar(id);
        return noContent();
    }

    @Operation(summary = "Envia o recurso (um por banimento)")
    @PostMapping("/banimentos/{id}/recurso")
    public ResponseEntity<ApiResponseBody<Void>> recorrer(@PathVariable Long id, @Valid @RequestBody GamesRecursoForm form) {
        service.recorrer(id, form.getTexto());
        return noContent();
    }

    @Operation(summary = "Decide um recurso; aceito, revoga o banimento")
    @PostMapping("/recursos/{id}/decisao")
    public ResponseEntity<ApiResponseBody<Void>> decidir(@PathVariable Long id, @Valid @RequestBody GamesDecisaoRecursoForm form) {
        service.decidirRecurso(id, form);
        return noContent();
    }
}
