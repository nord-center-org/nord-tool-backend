package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.ComputadorDto;
import br.com.nord_tool_backend.form.ComputadorComandoForm;
import br.com.nord_tool_backend.form.ComputadorPresencaForm;
import br.com.nord_tool_backend.service.ComputadorService;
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
@RequestMapping("/api/v1/nord-tool/computadores")
@Tag(name = "Meu computador", description = "Presença e versão dos computadores com o NordTool Exe")
public class ComputadorWriteController implements BaseResponse {

    private final ComputadorService service;

    @Operation(summary = "Sinal de presença do Exe (a cada minuto); devolve se a versão está abaixo da mínima. Mais de 10 computadores → 400")
    @PostMapping("/presenca")
    public ResponseEntity<ApiResponseBody<ComputadorDto>> registrarPresenca(@Valid @RequestBody ComputadorPresencaForm form) {
        return ok(service.registrarPresenca(form));
    }

    @Operation(summary = "Pede um comando ao Exe de um computador meu (MOSTRAR_NORDTOOL); ele recebe no próximo sinal. Computador de outra pessoa ou desconhecido → 404; offline → 422")
    @PostMapping("/{cdAparelho}/comandos")
    public ResponseEntity<ApiResponseBody<ComputadorDto>> pedirComando(@PathVariable String cdAparelho, @Valid @RequestBody ComputadorComandoForm form) {
        return ok(service.pedirComando(cdAparelho, form));
    }
}
