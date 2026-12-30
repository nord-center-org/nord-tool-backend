package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.NordHttpEnum;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.service.impl.WilddrawCompeticaoV2Service;
import tools.jackson.core.*;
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
@ConditionalOnProperty(name="wilddraw.competicao-v2.habilitada",havingValue="true")
@RequestMapping("/api/v1/nord-tool/games/wilddraw-competicao-v2")
public class WilddrawCompeticaoV2ReadController {
    private final WilddrawCompeticaoV2Service servico;private final ObjectMapper json;

    @GetMapping("/edicoes/{edicao}") public ResponseEntity<ApiResponseBody<WilddrawCompeticaoV2Service.Visao>> consultar(@PathVariable("edicao")String edicao){return ok(servico.consultar(edicao));}

    @GetMapping("/tentativas/{id}/prefixo")
    public ResponseEntity<ApiResponseBody<Object>> prefixo(@PathVariable("id")String id){return ok(servico.prefixo(uuid(id)));}

    private static UUID uuid(String s){if(s==null||!s.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}"))throw invalido();return UUID.fromString(s);}

    private static <T> ResponseEntity<ApiResponseBody<T>> ok(T r){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ApiResponseBody<>(NordHttpEnum.HTTP_200,NordHttpEnum.HTTP_200.getMensagem(),r));}

    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_COMPETICAO_INVALIDA","Pedido ou replay invalido.");}
}
