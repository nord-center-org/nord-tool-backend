package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.FinanceiroResponse;
import br.com.nord_tool_backend.dto.FinanceiroPerfilInvestidorDto;
import br.com.nord_tool_backend.form.FinanceiroPerfilInvestidorForm;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.FinanceiroPerfilInvestidorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/financeiro/perfil-investidor")
@Tag(name = "Financeiro", description = "Controle financeiro: perfil de investidor")
public class FinanceiroPerfilInvestidorWriteController implements FinanceiroResponse {

    private final FinanceiroPerfilInvestidorService service;

    @Operation(summary = "Responde (ou refaz) o questionário e grava o perfil do dono")
    @PostMapping
    public ResponseEntity<ApiResponseBody<FinanceiroPerfilInvestidorDto>> responder(@Valid @RequestBody FinanceiroPerfilInvestidorForm form,
            @AuthenticationPrincipal UsuarioAutenticado usuario) {
        return ok(service.responder(form, usuario == null ? null : usuario.getId()));
    }
}
