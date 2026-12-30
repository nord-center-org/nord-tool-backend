package br.com.nord_tool_backend.controller.read;
import br.com.nord_tool_backend.controller.response.*;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.service.impl.WilddrawComercioOficialServico;
import br.com.nord_tool_backend.service.impl.WilddrawComercioOficialServico.*;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.*;
@RestController
@RequiredArgsConstructor
@ConditionalOnProperty(name={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.comercio.habilitado","wilddraw.sala-reserva.habilitada"},havingValue="true")
@RequestMapping("/api/v1/nord-tool/games/wilddraw-comercio")
public class WilddrawComercioOficialReadController {
 private final WilddrawComercioOficialServico servico;private final ObjectMapper json;

 @GetMapping public ResponseEntity<ApiResponseBody<Cotacao>> cotar(){return ok(servico.cotar());}

 @GetMapping("/ofertas/{id}") public ResponseEntity<ApiResponseBody<Oferta>> consultar(@PathVariable String id){return ok(servico.consultar(uuid(id)));}

 @GetMapping("/historico") public ResponseEntity<ApiResponseBody<List<Recibo>>> historico(){return ok(servico.historico());}

 private static UUID uuid(String x){if(x==null||!x.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}"))throw invalido();return UUID.fromString(x);}

 private static <T> ResponseEntity<ApiResponseBody<T>> ok(T t){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ApiResponseBody<>(NordHttpEnum.HTTP_200,NordHttpEnum.HTTP_200.getMensagem(),t));}

 private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_COMERCIO_INVALIDO","Pedido invalido");}
}
