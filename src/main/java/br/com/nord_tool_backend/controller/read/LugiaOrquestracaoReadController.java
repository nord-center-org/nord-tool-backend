package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.service.LugiaOrquestracaoService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/v1/nord-tool/lugia/orquestracao")
@ConditionalOnProperty(name = "nord-tool.lugia.orquestracao.habilitada", havingValue = "true")
@RequiredArgsConstructor
public class LugiaOrquestracaoReadController implements BaseResponse {
    private final LugiaOrquestracaoService service;

    @GetMapping
    public ResponseEntity<ApiResponseBody<List<LugiaOrquestracaoService.Pedido>>> listar() throws IOException {
        return ok(service.listar());
    }
}
