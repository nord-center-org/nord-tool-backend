package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.DoacaoPixDto;
import br.com.nord_tool_backend.service.DoacaoPixService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/doacao-pix")
@Tag(name = "Configurações", description = "Pix de contribuição com o projeto")
public class DoacaoPixReadController implements BaseResponse {

    private final DoacaoPixService service;

    @Operation(summary = "Pix de contribuição (vazio quando não cadastrado)")
    @GetMapping
    public ResponseEntity<ApiResponseBody<DoacaoPixDto>> buscar() {
        return ok(service.buscar().orElse(null));
    }
}
