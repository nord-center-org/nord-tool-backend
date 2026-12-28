package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.FinanceiroResponse;
import br.com.nord_tool_backend.dto.FinanceiroImportacaoDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.form.FinanceiroRegraCategoriaForm;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.FinanceiroImportacaoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import jakarta.validation.Valid;
import java.io.IOException;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/financeiro/importacoes")
@Tag(name = "Financeiro", description = "Controle financeiro: importação de extrato")
public class FinanceiroImportacaoWriteController implements FinanceiroResponse {

    private final FinanceiroImportacaoService service;

    @Operation(summary = "Importa um extrato (OFX, CSV, XLSX ou PDF até 5 MB) de uma conta: confere cada movimentação contra o que "
            + "já está lançado (inclusive à mão), lança o resto como realizado e devolve o que achou. O arquivo não é guardado")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponseBody<FinanceiroImportacaoDto>> importar(@RequestParam("arquivo") MultipartFile arquivo,
            @RequestParam(value = "idPessoa", required = false) Long idPessoa, @RequestParam(value = "conta", required = false) String conta,
            @AuthenticationPrincipal UsuarioAutenticado usuario) {
        return created(service.importar(arquivo.getOriginalFilename(), bytes(arquivo), idPessoa, conta, usuario == null ? null : usuario.getId()));
    }

    @Operation(summary = "Tira a marca \"Revisar\" de um lançamento importado que a pessoa conferiu e está certo")
    @PostMapping("/lancamentos/{id}/revisado")
    public ResponseEntity<ApiResponseBody<Map<String, Boolean>>> revisado(@PathVariable Long id) {
        service.marcarRevisado(id);
        return ok(Map.of("inRevisado", true));
    }

    @Operation(summary = "Não é transferência: os dois lados do par voltam a contar como entrada e saída, em \"A classificar\"")
    @PostMapping("/lancamentos/{id}/nao-e-transferencia")
    public ResponseEntity<ApiResponseBody<Map<String, Boolean>>> naoETransferencia(@PathVariable Long id) {
        service.desfazerTransferencia(id);
        return ok(Map.of("inTransferencia", false));
    }

    @Operation(summary = "É transferência: pareia a saída e a entrada no mesmo valor, que saem dos totais de entrada e saída")
    @PostMapping("/lancamentos/{id}/transferencia/{idPar}")
    public ResponseEntity<ApiResponseBody<Map<String, Boolean>>> eTransferencia(@PathVariable Long id, @PathVariable Long idPar) {
        service.confirmarTransferencia(id, idPar);
        return ok(Map.of("inTransferencia", true));
    }

    @Operation(summary = "Desfaz a importação: apaga os lançamentos dela (todos precisam estar em mês aberto)")
    @PostMapping("/{id}/desfazer")
    public ResponseEntity<ApiResponseBody<FinanceiroImportacaoDto>> desfazer(@PathVariable Long id) {
        return ok(service.desfazer(id));
    }

    @Operation(summary = "Ensina a categoria: grava a regra (descrição → categoria) para as próximas importações e move os "
            + "importados em \"A classificar\" com essa descrição; devolve quantos mudaram")
    @PostMapping("/categorias")
    public ResponseEntity<ApiResponseBody<Map<String, Integer>>> aprender(@Valid @RequestBody FinanceiroRegraCategoriaForm form,
            @AuthenticationPrincipal UsuarioAutenticado usuario) {
        return ok(Map.of("qtReclassificados", service.aprenderCategoria(form, usuario == null ? null : usuario.getId())));
    }

    private static byte[] bytes(MultipartFile arquivo) {
        try {
            return arquivo.getBytes();
        } catch (IOException ex) {
            throw new EntradaInvalidaException("Não foi possível ler o arquivo enviado", ex);
        }
    }
}
