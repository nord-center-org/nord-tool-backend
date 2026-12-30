package br.com.nord_tool_backend.controller.write;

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
public class WilddrawCompeticaoV2Controller {
    private final WilddrawCompeticaoV2Service servico;private final ObjectMapper json;
    @GetMapping("/edicoes/{edicao}") public ResponseEntity<ApiResponseBody<WilddrawCompeticaoV2Service.Visao>> consultar(@PathVariable("edicao")String edicao){return ok(servico.consultar(edicao));}
    @PostMapping(path="/edicoes/{edicao}/tentativas",consumes="application/json")
    public ResponseEntity<ApiResponseBody<WilddrawCompeticaoV2Service.ReservaVisao>> iniciar(@PathVariable("edicao")String edicao,HttpServletRequest req)throws IOException{
        return ok(servico.iniciar(edicao,texto(corpo(req,4096,"particao"),"particao",512)));
    }
    @PostMapping(path="/tentativas/{id}/retomar",consumes="application/json")
    public ResponseEntity<ApiResponseBody<WilddrawCompeticaoV2Service.ReservaVisao>> retomar(@PathVariable("id")String id,HttpServletRequest req)throws IOException{
        return ok(servico.retomar(uuid(id),texto(corpo(req,4096,"particao"),"particao",512)));
    }
    @GetMapping("/tentativas/{id}/prefixo")
    public ResponseEntity<ApiResponseBody<Object>> prefixo(@PathVariable("id")String id){return ok(servico.prefixo(uuid(id)));}
    @PutMapping(path="/tentativas/{id}/prefixo",consumes="application/json")
    public ResponseEntity<ApiResponseBody<Object>> guardar(@PathVariable("id")String id,HttpServletRequest req)throws IOException{
        var n=corpo(req,1800000,"idOperacao","revisaoBase","terminal","quadros");var base=n.get("revisaoBase");
        if(!base.isIntegralNumber()||!base.canConvertToLong()||base.longValue()<0||base.longValue()>=9007199254740991L||!n.get("terminal").isBoolean())throw invalido();
        return ok(servico.guardarPrefixo(uuid(id),uuid(texto(n,"idOperacao",36)),base.longValue(),n.get("terminal").booleanValue(),n.get("quadros")));
    }
    @PostMapping(path="/tentativas/{id}/finalizar",consumes="application/json")
    public ResponseEntity<ApiResponseBody<WilddrawCompeticaoV2Service.Resultado>> finalizar(@PathVariable("id")String id,HttpServletRequest req)throws IOException{
        return ok(servico.finalizar(uuid(id),corpo(req,1800000,"quadros").get("quadros")));
    }
    private JsonNode corpo(HttpServletRequest req,int limite,String...campos)throws IOException{
        if(req.getContentLengthLong()>limite)throw invalido();byte[] b=req.getInputStream().readNBytes(limite+1);if(b.length==0||b.length>limite)throw invalido();
        try{
            try(JsonParser p=json.reader().with(tools.jackson.core.StreamReadFeature.STRICT_DUPLICATE_DETECTION).createParser(b)){int d=0,tokens=0;for(JsonToken t=p.nextToken();t!=null;t=p.nextToken()){if(++tokens>430000||t.isStructStart()&&++d>3)throw invalido();if(t.isStructEnd())d--;}}
            var n=json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(b);if(n==null||!n.isObject()||n.size()!=campos.length)throw invalido();for(String k:campos)if(!n.has(k))throw invalido();return n;
        }catch(JacksonException e){throw invalido();}
    }
    private static String texto(JsonNode n,String k,int max){var v=n.get(k);if(v==null||!v.isTextual()||v.textValue().isEmpty()||v.textValue().length()>max)throw invalido();return v.textValue();}
    private static UUID uuid(String s){if(s==null||!s.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}"))throw invalido();return UUID.fromString(s);}
    private static <T> ResponseEntity<ApiResponseBody<T>> ok(T r){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ApiResponseBody<>(NordHttpEnum.HTTP_200,NordHttpEnum.HTTP_200.getMensagem(),r));}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_COMPETICAO_INVALIDA","Pedido ou replay invalido.");}
}
