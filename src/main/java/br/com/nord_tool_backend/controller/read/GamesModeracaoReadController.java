package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.GamesBanimentoDto;
import br.com.nord_tool_backend.dto.GamesDenunciaDto;
import br.com.nord_tool_backend.dto.GamesRecursoDto;
import br.com.nord_tool_backend.service.GamesModeracaoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/games/moderacao")
@Tag(name = "Games", description = "Moderação das salas de jogo e de voz (SPEC-37 E04)")
public class GamesModeracaoReadController implements BaseResponse {
    private final GamesModeracaoService service;

    @Operation(summary = "Banimento vigente de quem pergunta (vazio se não houver)")
    @GetMapping("/meu-banimento")
    public ResponseEntity<ApiResponseBody<GamesBanimentoDto>> meuBanimento() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.meuBanimento()).getBody());
    }

    @Operation(summary = "Fila de denúncias abertas para revisão (administração dos Games)")
    @GetMapping("/denuncias")
    public ResponseEntity<ApiResponseBody<List<GamesDenunciaDto>>> fila() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.fila()).getBody());
    }

    @Operation(summary = "Recursos abertos para decisão (administração dos Games)")
    @GetMapping("/recursos")
    public ResponseEntity<ApiResponseBody<List<GamesRecursoDto>>> recursos() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(service.recursos()).getBody());
    }
}
