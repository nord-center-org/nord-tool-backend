package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.*;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.service.impl.WilddrawReliquiaOficialServico;
import tools.jackson.core.*;
import tools.jackson.databind.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;

@RestController
@RequiredArgsConstructor
@ConditionalOnProperty(name={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.progressao-v3.habilitada","wilddraw.competicao-v2.habilitada","wilddraw.progressao-v4.habilitada"},havingValue="true")
@RequestMapping("/api/v1/nord-tool/games/wilddraw-reliquias-oficiais")
public class WilddrawReliquiaOficialReadController {
    private final WilddrawReliquiaOficialServico servico;private final ObjectMapper json;

    @GetMapping public ResponseEntity<ApiResponseBody<WilddrawReliquiaOficialServico.Visao>> consultar(){return ok(servico.consultar());}

    private static <T> ResponseEntity<ApiResponseBody<T>> ok(T r){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ApiResponseBody<>(NordHttpEnum.HTTP_200,NordHttpEnum.HTTP_200.getMensagem(),r));}
}
