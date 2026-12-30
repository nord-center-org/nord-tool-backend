package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.form.MarketingRenderForm;
import br.com.nord_tool_backend.service.MarketingRenderService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.Valid;
import java.io.IOException;

@RestController
@RequestMapping("/api/v1/nord-tool/marketing/renderizacoes")
@ConditionalOnProperty(name = "nord.marketing.render.habilitado", havingValue = "true")
@RequiredArgsConstructor
public class MarketingRenderController implements BaseResponse {
    private final MarketingRenderService spool;

    @PostMapping
    public ResponseEntity<ApiResponseBody<MarketingRenderService.Trabalho>> criar(@Valid @RequestBody MarketingRenderForm form)
            throws IOException {
        return created(spool.criar(form));
    }

}
