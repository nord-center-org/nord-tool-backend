package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.NordHttpEnum;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.service.impl.WilddrawEconomiaEquipamentoServico;
import br.com.nord_tool_backend.service.impl.WilddrawEconomiaVersoesServico;
import br.com.nord_tool_backend.service.impl.WilddrawEconomiaProgressaoServico.PerfilV2;
import br.com.nord_tool_backend.service.impl.WilddrawEconomiaServico;
import tools.jackson.core.*;
import tools.jackson.databind.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.*;

@RestController
@ConditionalOnProperty(name={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.progressao-v3.habilitada"},havingValue="true")
@RequestMapping("/api/v1/nord-tool/games/wilddraw-progressao-v3")
public class WilddrawEconomiaProgressaoV3Controller {
    private static final long MAX_REV=9007199254740991L;
    private static final int MAX_BODY=950000;
    private final WilddrawEconomiaVersoesServico servico;
    private final WilddrawEconomiaEquipamentoServico equipamento;
    private final WilddrawEconomiaServico base;
    private final ObjectMapper json;
    public WilddrawEconomiaProgressaoV3Controller(WilddrawEconomiaVersoesServico servico,@Qualifier("wilddrawEquipamentoV3") WilddrawEconomiaEquipamentoServico equipamento,WilddrawEconomiaServico base,ObjectMapper json){
        this.servico=servico;this.equipamento=equipamento;this.base=base;this.json=json;
    }
    @GetMapping("/perfil") public ResponseEntity<ApiResponseBody<PerfilV2>> perfil(){return ok(servico.perfil());}
    @GetMapping("/partidas/aberta") public ResponseEntity<ApiResponseBody<Object>> aberta(){return ok(servico.aberta());}
    @GetMapping("/operacoes/{id}") public ResponseEntity<ApiResponseBody<Object>> operacao(@PathVariable("id")String id){return ok(servico.consultarOperacao(uuid(id)));}
    @GetMapping("/partidas/{id}") public ResponseEntity<ApiResponseBody<Object>> consultar(@PathVariable("id")String id){return ok(servico.consultar(uuid(id)));}
    @GetMapping("/partidas/{id}/recibo") public ResponseEntity<ApiResponseBody<Object>> recibo(@PathVariable("id")String id){return ok(servico.consultarRecibo(uuid(id)));}
    @PostMapping(path="/partidas",consumes="application/json")
    public ResponseEntity<ApiResponseBody<Object>> emitir(HttpServletRequest req)throws IOException{
        var n=corpo(req,4096,"idOperacao","idLease","epoch","capitulo");
        return ok(servico.emitir(uuid(n,"idOperacao"),uuid(n,"idLease"),epoch(n),(int)inteiro(n.get("capitulo"),1,1000000)));
    }
    @PostMapping(path="/partidas/{id}/liquidar",consumes="application/json")
    public ResponseEntity<ApiResponseBody<Object>> liquidar(@PathVariable("id")String id,HttpServletRequest req)throws IOException{
        var n=corpo(req,MAX_BODY,"idLease","epoch","quadros");return ok(servico.liquidar(uuid(id),uuid(n,"idLease"),epoch(n),n.get("quadros")));
    }
    @GetMapping("/partidas/{id}/prefixo")
    public ResponseEntity<ApiResponseBody<WilddrawEconomiaServico.Prefixo>> prefixo(@PathVariable("id")String id){
        UUID p=uuid(id);servico.consultar(p);return ok(base.prefixo(p));
    }
    @PutMapping(path="/partidas/{id}/prefixo",consumes="application/json")
    public ResponseEntity<ApiResponseBody<WilddrawEconomiaServico.Prefixo>> guardarPrefixo(@PathVariable("id")String id,HttpServletRequest req)throws IOException{
        var n=corpo(req,MAX_BODY,"idLease","epoch","idOperacao","revisaoBase","terminalDeclarado","quadros");
        UUID p=uuid(id);servico.consultar(p);
        var t=n.get("terminalDeclarado");if(!t.isBoolean())throw invalido();
        return ok(base.guardarPrefixo(p,uuid(n,"idLease"),epoch(n),uuid(n,"idOperacao"),inteiro(n.get("revisaoBase"),0,MAX_REV-1),t.booleanValue(),n.get("quadros")));
    }
    @PostMapping(path="/partidas/{id}/transferir",consumes="application/json")
    public ResponseEntity<ApiResponseBody<Object>> transferir(@PathVariable("id")String id,HttpServletRequest req)throws IOException{
        var n=corpo(req,4096,"idLease","epoch","confirmar");confirmar(n);UUID p=uuid(id);servico.consultar(p);
        base.transferir(p,uuid(n,"idLease"),epoch(n));return ok(servico.consultar(p));
    }
    @PostMapping(path="/partidas/{id}/cancelar",consumes="application/json")
    public ResponseEntity<ApiResponseBody<Object>> cancelar(@PathVariable("id")String id,HttpServletRequest req)throws IOException{
        var n=corpo(req,4096,"idLease","epoch","confirmar");confirmar(n);UUID p=uuid(id);servico.consultar(p);
        base.cancelar(p,uuid(n,"idLease"),epoch(n));return ok(servico.consultar(p));
    }
    @PutMapping(path="/equipamentos",consumes="application/json")
    public ResponseEntity<ApiResponseBody<Map<String,String>>> equipar(HttpServletRequest req)throws IOException{
        var n=corpo(req,4096,"slot","item");return ok(equipamento.equipar(texto(n,"slot"),texto(n,"item")));
    }
    @DeleteMapping("/equipamentos/{slot}")
    public ResponseEntity<ApiResponseBody<Map<String,String>>> desequipar(@PathVariable("slot")String slot){return ok(equipamento.desequipar(slot));}
    @PutMapping(path="/inventario/mover",consumes="application/json")
    public ResponseEntity<ApiResponseBody<br.com.nord_tool_backend.service.impl.WilddrawEconomiaProgressaoServico.ItemVisao>> mover(HttpServletRequest req)throws IOException{
        var n=corpo(req,4096,"item","destino");return ok(equipamento.mover(texto(n,"item"),texto(n,"destino")));
    }
    private JsonNode corpo(HttpServletRequest req,int limite,String...campos)throws IOException{
        if(req.getContentLengthLong()>limite)throw invalido();
        byte[] bytes=req.getInputStream().readNBytes(limite+1);
        if(bytes.length==0||bytes.length>limite)throw invalido();
        try{
            try(JsonParser p=json.reader().with(tools.jackson.core.StreamReadFeature.STRICT_DUPLICATE_DETECTION).createParser(bytes)){
                int d=0,tokens=0;
                for(JsonToken t=p.nextToken();t!=null;t=p.nextToken()){
                    if(++tokens>300000)throw invalido();if(t.isStructStart()&&++d>8)throw invalido();if(t.isStructEnd())d--;
                }
            }
            var n=json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(bytes);
            if(n==null||!n.isObject()||n.size()!=campos.length)throw invalido();for(String k:campos)if(!n.has(k))throw invalido();return n;
        }catch(JacksonException e){throw invalido();}
    }
    private static String texto(JsonNode n,String k){var v=n.get(k);if(v==null||!v.isTextual()||v.textValue().length()>180)throw invalido();return v.textValue();}
    private static UUID uuid(JsonNode n,String k){return uuid(texto(n,k));}
    private static UUID uuid(String s){if(s==null||!s.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}"))throw invalido();return UUID.fromString(s);}
    private static long inteiro(JsonNode n,long a,long b){if(n==null||!n.isIntegralNumber()||!n.canConvertToLong()||n.longValue()<a||n.longValue()>b)throw invalido();return n.longValue();}
    private static long epoch(JsonNode n){return inteiro(n.get("epoch"),1,MAX_REV);}
    private static void confirmar(JsonNode n){if(!n.get("confirmar").isBoolean()||!n.get("confirmar").booleanValue())throw invalido();}
    private static <T> ResponseEntity<ApiResponseBody<T>> ok(T r){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ApiResponseBody<>(NordHttpEnum.HTTP_200,NordHttpEnum.HTTP_200.getMensagem(),r));}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_PROGRESSAO_INVALIDA","Operação ou corpo inválido.");}
}
