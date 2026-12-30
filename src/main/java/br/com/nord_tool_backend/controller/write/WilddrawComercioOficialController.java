package br.com.nord_tool_backend.controller.write;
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
public class WilddrawComercioOficialController {
 private final WilddrawComercioOficialServico servico;private final ObjectMapper json;
 @GetMapping public ResponseEntity<ApiResponseBody<Cotacao>> cotar(){return ok(servico.cotar());}
 @GetMapping("/ofertas/{id}") public ResponseEntity<ApiResponseBody<Oferta>> consultar(@PathVariable String id){return ok(servico.consultar(uuid(id)));}
 @GetMapping("/historico") public ResponseEntity<ApiResponseBody<List<Recibo>>> historico(){return ok(servico.historico());}
 @PostMapping(path="/ofertas",consumes="application/json") public ResponseEntity<ApiResponseBody<Oferta>> publicar(HttpServletRequest r)throws IOException{
  var n=ler(r,"idOperacao","item","modalidade","preco","desejada");return ok(servico.publicar(uuid(texto(n,"idOperacao")),texto(n,"item"),texto(n,"modalidade"),(int)numero(n,"preco",1000000),opcional(n,"desejada")));
 }
 @PostMapping("/ofertas/{id}/cancelar") public ResponseEntity<ApiResponseBody<Oferta>> cancelar(@PathVariable String id){return ok(servico.cancelar(uuid(id)));}
 @PostMapping(path="/ofertas/{id}/aceitar",consumes="application/json") public ResponseEntity<ApiResponseBody<Recibo>> aceitar(@PathVariable String id,HttpServletRequest r)throws IOException{
  var n=ler(r,"idOperacao","revisaoBase","itemPermuta");return ok(servico.aceitar(uuid(texto(n,"idOperacao")),uuid(id),numero(n,"revisaoBase",9007199254740990L),opcional(n,"itemPermuta")));
 }
 private JsonNode ler(HttpServletRequest r,String... campos)throws IOException{
  if(r.getContentLengthLong()>4096)throw invalido();byte[] bytes=r.getInputStream().readNBytes(4097);if(bytes.length==0||bytes.length>4096)throw invalido();
  try(JsonParser p=json.reader().with(tools.jackson.core.StreamReadFeature.STRICT_DUPLICATE_DETECTION).createParser(bytes)){JsonNode n=json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(p);if(n==null||!n.isObject()||n.size()!=campos.length)throw invalido();for(String k:campos)if(!n.has(k))throw invalido();return n;}catch(tools.jackson.core.JacksonException e){throw invalido();}
 }
 private static String texto(JsonNode n,String k){var v=n.get(k);if(!v.isTextual())throw invalido();return v.textValue();}
 private static String opcional(JsonNode n,String k){return n.get(k).isNull()?null:texto(n,k);}
 private static long numero(JsonNode n,String k,long max){var v=n.get(k);if(!v.isIntegralNumber()||!v.canConvertToLong()||v.longValue()<0||v.longValue()>max)throw invalido();return v.longValue();}
 private static UUID uuid(String x){if(x==null||!x.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}"))throw invalido();return UUID.fromString(x);}
 private static <T> ResponseEntity<ApiResponseBody<T>> ok(T t){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ApiResponseBody<>(NordHttpEnum.HTTP_200,NordHttpEnum.HTTP_200.getMensagem(),t));}
 private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_COMERCIO_INVALIDO","Pedido invalido");}
}