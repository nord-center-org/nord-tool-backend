package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.ExportacaoPreparadaDto;
import br.com.nord_tool_backend.service.ExportacaoDadosService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/conta/dados/exportacao")
@Tag(name = "Conta", description = "Os dados da própria pessoa")
public class ExportacaoDadosReadController implements BaseResponse {

    private final ExportacaoDadosService service;

    @Operation(summary = "Módulos que podem ser baixados um por vez")
    @GetMapping("/modulos")
    public ResponseEntity<ApiResponseBody<List<String>>> modulos() {
        return ok(service.modulos());
    }

    /**
     * Escreve o ZIP direto na resposta, na própria requisição (sem async, para não haver tempo-limite no meio). Os
     * erros de login, de módulo e do limite de 24 horas saem antes do primeiro byte, com o corpo de erro padrão.
     */
    @Operation(summary = "Baixa os meus dados num ZIP: todos, ou um módulo com ?modulo=")
    @GetMapping
    public void baixar(@RequestParam(required = false) String modulo, HttpServletResponse resposta) throws IOException {
        ExportacaoPreparadaDto exportacao = service.preparar(modulo);
        resposta.setContentType("application/zip");
        resposta.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(exportacao.nomeArquivo(), StandardCharsets.UTF_8).build().toString());
        resposta.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        service.escrever(exportacao, resposta.getOutputStream());
    }
}
