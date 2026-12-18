package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.DoacaoPixDto;
import br.com.nord_tool_backend.form.DoacaoPixForm;
import br.com.nord_tool_backend.service.DoacaoPixService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/doacao-pix")
@Tag(name = "Configurações", description = "Pix de contribuição com o projeto")
public class DoacaoPixWriteController implements BaseResponse {

    private final DoacaoPixService service;

    @Operation(summary = "Cadastra ou apaga (chave vazia) o Pix de contribuição; só administradores")
    @PutMapping
    public ResponseEntity<ApiResponseBody<DoacaoPixDto>> salvar(@Valid @RequestBody DoacaoPixForm form) {
        return ok(service.salvar(form).orElse(null));
    }
}
