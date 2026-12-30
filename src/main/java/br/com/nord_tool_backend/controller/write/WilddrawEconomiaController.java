package br.com.nord_tool_backend.controller.write;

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
public class WilddrawEconomiaController {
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
    @PutMapping(path="/partidas/{id}/prefixo",consumes="application/json")
    public ResponseEntity<ApiResponseBody<Prefixo>> guardarPrefixo(@PathVariable("id") String id,HttpServletRequest req)throws IOException{
        var n=ler(req,MAX_CORPO,"idLease","epoch","idOperacao","revisaoBase","terminalDeclarado","quadros");
        var base=n.get("revisaoBase");var t=n.get("terminalDeclarado");
        if(!base.isIntegralNumber()||!base.canConvertToLong()||base.longValue()<0||base.longValue()>=MAX_EPOCH||!t.isBoolean())throw invalido();
        return ok(servico.guardarPrefixo(uuid(id),uuid(n,"idLease"),epoch(n),uuid(n,"idOperacao"),base.longValue(),t.booleanValue(),n.get("quadros")));
    }
    @GetMapping("/partidas/{id}/recibo")
    public ResponseEntity<ApiResponseBody<Liquidacao>> recibo(@PathVariable("id") String id){return ok(servico.consultarRecibo(uuid(id)));}

    @PostMapping(path="/partidas",consumes="application/json")
    public ResponseEntity<ApiResponseBody<Ticket>> emitir(HttpServletRequest req)throws IOException{
        var n=ler(req,4096,"idOperacao","idLease","epoch");
        return ok(servico.emitir(uuid(n,"idOperacao"),uuid(n,"idLease"),epoch(n)));
    }
    @PostMapping(path="/partidas/{id}/transferir",consumes="application/json")
    public ResponseEntity<ApiResponseBody<Ticket>> transferir(@PathVariable("id") String id,HttpServletRequest req)throws IOException{
        var n=ler(req,4096,"idLease","epoch","confirmar");
        confirmar(n);return ok(servico.transferir(uuid(id),uuid(n,"idLease"),epoch(n)));
    }
    @PostMapping(path="/partidas/{id}/cancelar",consumes="application/json")
    public ResponseEntity<ApiResponseBody<Ticket>> cancelar(@PathVariable("id") String id,HttpServletRequest req)throws IOException{
        var n=ler(req,4096,"idLease","epoch","confirmar");
        confirmar(n);return ok(servico.cancelar(uuid(id),uuid(n,"idLease"),epoch(n)));
    }
    @PostMapping(path="/partidas/{id}/liquidar",consumes="application/json")
    public ResponseEntity<ApiResponseBody<Liquidacao>> liquidar(@PathVariable("id") String id,HttpServletRequest req)throws IOException{
        var n=ler(req,MAX_CORPO,"idLease","epoch","quadros");
        return ok(servico.liquidar(uuid(id),uuid(n,"idLease"),epoch(n),n.get("quadros")));
    }
    private JsonNode ler(HttpServletRequest req,int limite,String... campos)throws IOException{
        if(req.getContentLengthLong()>limite)throw invalido();
        byte[] bytes=req.getInputStream().readNBytes(limite+1);
        if(bytes.length==0||bytes.length>limite)throw invalido();
        try{
            try(JsonParser p=json.reader().with(tools.jackson.core.StreamReadFeature.STRICT_DUPLICATE_DETECTION).createParser(bytes)){

                int d=0,tokens=0;for(JsonToken t=p.nextToken();t!=null;t=p.nextToken()){
                    if(++tokens>MAX_TOKENS)throw invalido();
                    if(t.isStructStart()&&++d>8)throw invalido();
                    if(t.isStructEnd())d--;
                }
            }
            var n=json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(bytes);
            if(n==null||!n.isObject()||n.size()!=campos.length)throw invalido();
            for(String c:campos)if(!n.has(c))throw invalido();return n;
        }catch(tools.jackson.core.JacksonException e){throw invalido();}
    }
    private static UUID uuid(JsonNode n,String chave){var v=n.get(chave);if(!v.isTextual())throw invalido();return uuid(v.textValue());}
    private static UUID uuid(String v){if(v==null||!v.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}"))throw invalido();return UUID.fromString(v);}
    private static long epoch(JsonNode n){var e=n.get("epoch");if(!e.isIntegralNumber()||!e.canConvertToLong()||e.longValue()<1||e.longValue()>MAX_EPOCH)throw invalido();return e.longValue();}
    private static void confirmar(JsonNode n){if(!n.get("confirmar").isBoolean()||!n.get("confirmar").booleanValue())throw invalido();}
    private static <T> ResponseEntity<ApiResponseBody<T>> ok(T r){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ApiResponseBody<>(NordHttpEnum.HTTP_200,NordHttpEnum.HTTP_200.getMensagem(),r));}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_ECONOMIA_INVALIDA","Operação ou corpo inválido.");}
}
