package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.NordHttpEnum;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.service.impl.WilddrawDescarteOficialServico;
import br.com.nord_tool_backend.service.impl.WilddrawDescarteOficialServico.*;
import tools.jackson.core.*;
import tools.jackson.databind.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@ConditionalOnProperty(name={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.loja.habilitada","wilddraw.oficina.habilitada","wilddraw.mercadores.habilitada","wilddraw.descarte.habilitada"},havingValue="true")
@RequestMapping("/api/v1/nord-tool/games/wilddraw-progressao/descarte")
public class WilddrawDescarteOficialController {
    private final WilddrawDescarteOficialServico servico;
    private final ObjectMapper json;
    @GetMapping("/cotacao") public ResponseEntity<ApiResponseBody<Cotacao>> cotar(){return ok(servico.cotar());}
    @GetMapping("/operacoes/{id}") public ResponseEntity<ApiResponseBody<Recibo>> consultar(@PathVariable("id")String id){return ok(servico.consultar(uuid(id)));}
    @PutMapping(path="/favorito",consumes="application/json") public ResponseEntity<ApiResponseBody<Favorito>> favorito(HttpServletRequest req)throws IOException{
        var n=corpo(req,2);var f=n.get("favorito");if(f==null||!f.isBoolean())throw invalido();return ok(servico.favoritar(texto(n,"item"),f.booleanValue()));
    }
    private static class Pedido {UUID op;String versao;String acao;String item;long base;Pedido(UUID op,String versao,String acao,String item,long base){this.op=op;this.versao=versao;this.acao=acao;this.item=item;this.base=base;}}
    @PostMapping(path="/operacoes",consumes="application/json") public ResponseEntity<ApiResponseBody<Recibo>> executar(HttpServletRequest req)throws IOException{var p=pedido(req);return ok(servico.executar(p.op,p.versao,p.acao,p.item,p.base));}
    @PostMapping(path="/abandonos",consumes="application/json") public ResponseEntity<ApiResponseBody<Recibo>> abandonar(HttpServletRequest req)throws IOException{var p=pedido(req);return ok(servico.abandonar(p.op,p.versao,p.acao,p.item,p.base));}
    private Pedido pedido(HttpServletRequest req)throws IOException{
        var n=corpo(req,5);var rev=n.get("revisaoBase");if(rev==null||!rev.isIntegralNumber()||!rev.canConvertToLong())throw invalido();return new Pedido(uuid(texto(n,"idOperacao")),texto(n,"versao"),texto(n,"acao"),texto(n,"item"),rev.longValue());
    }
    private JsonNode corpo(HttpServletRequest req,int campos)throws IOException{
        if(req.getContentLengthLong()>4096)throw invalido();byte[] b=req.getInputStream().readNBytes(4097);if(b.length==0||b.length>4096)throw invalido();
        try{
            try(JsonParser p=json.reader().with(tools.jackson.core.StreamReadFeature.STRICT_DUPLICATE_DETECTION).createParser(b)){int d=0,tokens=0;for(JsonToken t=p.nextToken();t!=null;t=p.nextToken()){if(++tokens>32||t.isStructStart()&&++d>1)throw invalido();if(t.isStructEnd())d--;}}
            var n=json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(b);if(n==null||!n.isObject()||n.size()!=campos)throw invalido();return n;
        }catch(JacksonException e){throw invalido();}
    }
    private static String texto(JsonNode n,String k){var v=n.get(k);if(v==null||!v.isTextual()||v.textValue().length()>160)throw invalido();return v.textValue();}
    private static UUID uuid(String s){if(s==null||!s.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}"))throw invalido();return UUID.fromString(s);}
    private static <T> ResponseEntity<ApiResponseBody<T>> ok(T r){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ApiResponseBody<>(NordHttpEnum.HTTP_200,NordHttpEnum.HTTP_200.getMensagem(),r));}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_DESCARTE_INVALIDO","Pedido oficial invalido.");}
}
