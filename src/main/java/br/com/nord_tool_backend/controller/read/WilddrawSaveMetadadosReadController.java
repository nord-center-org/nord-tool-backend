package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.NordHttpEnum;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.service.impl.WilddrawSaveMetadadosServico;
import br.com.nord_tool_backend.service.impl.WilddrawSaveMetadadosServico.*;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@ConditionalOnProperty(name={"wilddraw.save.habilitado","wilddraw.save-metadados.habilitado"},havingValue="true")
@RequestMapping("/api/v1/nord-tool/games/wilddraw-save/metadados")
public class WilddrawSaveMetadadosReadController {
    private static final int LIMITE=1_050_000;
    private final WilddrawSaveMetadadosServico save;
    private final ObjectMapper json;

    @GetMapping public ResponseEntity<ApiResponseBody<Visao>> ler(){return resposta(true,save.ler());}

    private static <T> ResponseEntity<ApiResponseBody<T>> resposta(boolean ok,T resultado){
        var s=ok?NordHttpEnum.HTTP_200:NordHttpEnum.HTTP_409;
        return ResponseEntity.status(s.getStatus()).cacheControl(CacheControl.noStore()).body(new ApiResponseBody<>(s,s.getMensagem(),resultado));
    }
}
