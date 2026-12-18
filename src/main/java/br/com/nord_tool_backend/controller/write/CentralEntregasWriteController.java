package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.CentralEntregasDto;
import br.com.nord_tool_backend.service.CentralEntregasService;
import br.com.nord_tool_backend.service.GithubOAuthService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/central-equipe/entregas")
public class CentralEntregasWriteController implements BaseResponse {
    private final CentralEntregasService entregas;
    private final GithubOAuthService github;

    @PostMapping("/github/conectar")
    public ResponseEntity<ApiResponseBody<GithubOAuthService.Inicio>> conectar() {
        return ok(github.iniciar());
    }

    @GetMapping("/github/callback")
    public ResponseEntity<Void> callback(@RequestParam(required = false) String state,
                                        @RequestParam(required = false) String code,
                                        @RequestParam(required = false) String error) {
        return ResponseEntity.status(HttpStatus.SEE_OTHER).cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer").location(github.receber(state, code, error)).build();
    }

    @PostMapping("/github/confirmar")
    public ResponseEntity<ApiResponseBody<Map<String, Object>>> confirmar(@Valid @RequestBody Retorno form) {
        return ok(Map.of("githubConectado", true, "githubLogin", github.confirmar(form.getState())));
    }

    @PostMapping("/github/desconectar")
    public ResponseEntity<ApiResponseBody<Map<String, Object>>> desconectar() {
        github.desconectar();
        return ok(Map.of("githubConectado", false));
    }

    @Data
    public static class Retorno {
        @NotBlank
        @Pattern(regexp = "[A-Za-z0-9_-]{43}")
        private String state;
    }

    @PostMapping("/repos/{repo}/pulls/{numero}/merge")
    public ResponseEntity<ApiResponseBody<CentralEntregasDto.ResultadoMerge>> merge(
            @PathVariable String repo, @PathVariable int numero, @Valid @RequestBody Confirmacao form) {
        return ok(entregas.merge(repo, numero, form.getSha()));
    }

    @Data
    public static class Confirmacao {
        @NotBlank
        @Pattern(regexp = "[a-fA-F0-9]{40}")
        private String sha;
    }
}
