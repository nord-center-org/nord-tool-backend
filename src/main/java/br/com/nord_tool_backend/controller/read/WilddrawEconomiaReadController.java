package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.NordHttpEnum;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.service.impl.WilddrawEconomiaServico;
import br.com.nord_tool_backend.service.impl.WilddrawEconomiaServico.*;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.UUID;

/** API experimental desligada por padrão; fonte oficial apenas do recorte inicial verificado.
 * Nenhuma rota aceita saldo, pontuação, regras, id da conta ou equipamento de cliente. */
@RestController
@RequiredArgsConstructor
@ConditionalOnProperty(name={"wilddraw.save.habilitado","wilddraw.economia.habilitada"},havingValue="true")
@RequestMapping("/api/v1/nord-tool/games/wilddraw-economia")
public class WilddrawEconomiaReadController {
    private static final int MAX_CORPO=950000,MAX_TOKENS=300000;
    private static final long MAX_EPOCH=9007199254740991L;
    private final WilddrawEconomiaServico servico;
    private final ObjectMapper json;

    @GetMapping("/carteira")
    public ResponseEntity<ApiResponseBody<Carteira>> carteira(){return ok(servico.carteira());}

    @GetMapping("/partidas/aberta")
    public ResponseEntity<ApiResponseBody<Ticket>> aberta(){return ok(servico.aberta());}

    @GetMapping("/partidas/{id}")
    public ResponseEntity<ApiResponseBody<Ticket>> consultar(@PathVariable("id") String id){return ok(servico.consultar(uuid(id)));}

    @GetMapping("/partidas/{id}/prefixo")
    public ResponseEntity<ApiResponseBody<Prefixo>> prefixo(@PathVariable("id") String id){return ok(servico.prefixo(uuid(id)));}

    @GetMapping("/partidas/{id}/recibo")
    public ResponseEntity<ApiResponseBody<Liquidacao>> recibo(@PathVariable("id") String id){return ok(servico.consultarRecibo(uuid(id)));}

    private static UUID uuid(JsonNode n,String chave){var v=n.get(chave);if(!v.isTextual())throw invalido();return uuid(v.textValue());}

    private static UUID uuid(String v){if(v==null||!v.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}"))throw invalido();return UUID.fromString(v);}

    private static <T> ResponseEntity<ApiResponseBody<T>> ok(T r){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ApiResponseBody<>(NordHttpEnum.HTTP_200,NordHttpEnum.HTTP_200.getMensagem(),r));}

    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_ECONOMIA_INVALIDA","Operação ou corpo inválido.");}
}
