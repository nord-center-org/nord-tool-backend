package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.AcessoUsuarioDto;
import br.com.nord_tool_backend.form.AcessoUsuarioForm;
import br.com.nord_tool_backend.service.AcessoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/administracao/acessos")
@Tag(name = "Acessos", description = "Perfis e acessos por usuário (só administradores)")
public class AcessoWriteController implements BaseResponse {

    private final AcessoService service;

    @Operation(summary = "Define os acessos mínimos de um cargo (valem para todo usuário do cargo)")
    @PutMapping("/cargos/{idCargo}")
    public ResponseEntity<ApiResponseBody<br.com.nord_tool_backend.dto.AcessoCargoDto>> salvarCargo(@PathVariable Integer idCargo,
            @Valid @RequestBody br.com.nord_tool_backend.form.AcessosCargoForm form) {
        return ok(service.salvarAcessosCargo(idCargo, form.getAcessos()));
    }

    @Operation(summary = "Define o superior direto do usuário (nulo tira); não aceita ciclo")
    @PutMapping("/{id}/superior")
    public ResponseEntity<ApiResponseBody<AcessoUsuarioDto>> definirSuperior(@PathVariable Long id,
            @RequestBody br.com.nord_tool_backend.form.SuperiorForm form) {
        return ok(service.definirSuperior(id, form.getIdSuperior()));
    }

    @Operation(summary = "Aprova (com as fases) ou recusa um cadastro pendente")
    @PutMapping("/{id}/cadastro")
    public ResponseEntity<ApiResponseBody<AcessoUsuarioDto>> decidirCadastro(@PathVariable Long id,
            @Valid @RequestBody br.com.nord_tool_backend.form.DecisaoCadastroForm form) {
        return ok(service.decidirCadastro(id, form));
    }

    @Operation(summary = "Salva nome, celular, empresa e cargo do usuário")
    @PutMapping("/{id}/dados")
    public ResponseEntity<ApiResponseBody<AcessoUsuarioDto>> salvarDados(@PathVariable Long id,
            @Valid @RequestBody br.com.nord_tool_backend.form.DadosUsuarioForm form) {
        return ok(service.salvarDados(id, form));
    }

    @Operation(summary = "Reseta a senha: gera uma provisória (72 h) e a pessoa cria a nova no próximo login")
    @org.springframework.web.bind.annotation.PostMapping("/{id}/resetar-senha")
    public ResponseEntity<ApiResponseBody<br.com.nord_tool_backend.dto.SenhaProvisoriaDto>> resetarSenha(@PathVariable Long id) {
        return ok(service.resetarSenha(id));
    }

    @Operation(summary = "Vincula um colaborador antigo a um usuário (idUsuario nulo desfaz) e completa o histórico de chaves")
    @PutMapping("/colaboradores-legados/{idUser}")
    public ResponseEntity<ApiResponseBody<br.com.nord_tool_backend.dto.ColaboradorLegadoDto>> vincular(@PathVariable Long idUser,
            @RequestBody br.com.nord_tool_backend.form.VinculoColaboradorForm form) {
        return ok(service.vincularColaborador(idUser, form.getIdUsuario()));
    }

    @Operation(summary = "Salva perfil, situação e nível por módulo do usuário (ele entra de novo com os acessos novos)")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponseBody<AcessoUsuarioDto>> salvar(@PathVariable Long id, @Valid @RequestBody AcessoUsuarioForm form) {
        return ok(service.salvar(id, form));
    }
}
