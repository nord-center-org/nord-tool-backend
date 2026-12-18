package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.service.LugiaOrquestracaoService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/v1/nord-tool/lugia/orquestracao")
@ConditionalOnProperty(name = "nord-tool.lugia.orquestracao.habilitada", havingValue = "true")
@RequiredArgsConstructor
public class LugiaOrquestracaoController implements BaseResponse {
    private final LugiaOrquestracaoService service;

    @GetMapping
    public ResponseEntity<ApiResponseBody<List<LugiaOrquestracaoService.Pedido>>> listar() throws IOException {
        return ok(service.listar());
    }

    @PostMapping
    public ResponseEntity<ApiResponseBody<LugiaOrquestracaoService.Pedido>> criar(@Valid @RequestBody Novo f) throws IOException {
        return created(service.criar(f.tarefa, f.provedores));
    }

    @PutMapping("/{id}/aprovar")
    public ResponseEntity<ApiResponseBody<LugiaOrquestracaoService.Pedido>> aprovar(@PathVariable String id) throws IOException {
        return ok(service.aprovar(id));
    }

    @PutMapping("/{id}/cancelar")
    public ResponseEntity<ApiResponseBody<LugiaOrquestracaoService.Pedido>> cancelar(@PathVariable String id) throws IOException {
        return ok(service.cancelar(id));
    }

    @PostMapping("/executor/reservar")
    public ResponseEntity<ApiResponseBody<LugiaOrquestracaoService.Trabalho>> reservar(@Valid @RequestBody Reserva f) throws IOException {
        return ok(service.reservar(f.provedor));
    }

    @PutMapping("/{id}/executor/concluir")
    public ResponseEntity<ApiResponseBody<Void>> concluir(@PathVariable String id, @Valid @RequestBody Conclusao f) throws IOException {
        service.concluir(id, f.provedor, f.reserva, f.estado, f.resultado);
        return noContent();
    }

    @Data public static class Novo {
        @NotBlank @Size(max = 3200) private String tarefa;
        @NotEmpty @Size(max = 4) private List<String> provedores;
    }
    @Data public static class Reserva {
        @NotBlank @Size(max = 16) private String provedor;
    }
    @Data public static class Conclusao {
        @NotBlank @Size(max = 16) private String provedor;
        @NotBlank @Size(max = 36) private String reserva;
        @NotBlank @Size(max = 16) private String estado;
        @NotBlank @Size(max = 12000) private String resultado;
    }
}
