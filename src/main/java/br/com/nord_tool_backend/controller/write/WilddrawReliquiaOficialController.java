package br.com.nord_tool_backend.controller.write;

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
public class WilddrawReliquiaOficialController {
    private final WilddrawReliquiaOficialServico servico;private final ObjectMapper json;
    @GetMapping public ResponseEntity<ApiResponseBody<WilddrawReliquiaOficialServico.Visao>> consultar(){return ok(servico.consultar());}
    @PutMapping(consumes="application/json")
    public ResponseEntity<ApiResponseBody<WilddrawReliquiaOficialServico.Visao>> selecionar(HttpServletRequest req)throws IOException{
        if(req.getContentLengthLong()>1024)throw invalido();
        byte[] b=req.getInputStream().readNBytes(1025);if(b.length==0||b.length>1024)throw invalido();
        try{
            JsonNode n;
            try(JsonParser p=json.reader().with(tools.jackson.core.StreamReadFeature.STRICT_DUPLICATE_DETECTION).createParser(b)){n=json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(p);}
            if(n==null||!n.isObject()||n.size()!=1||!n.has("id")||!(n.get("id").isNull()||n.get("id").isTextual()))throw invalido();
            return ok(servico.selecionar(n.get("id").textValue()));
        }catch(JacksonException e){throw invalido();}
    }
    private static <T> ResponseEntity<ApiResponseBody<T>> ok(T r){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ApiResponseBody<>(NordHttpEnum.HTTP_200,NordHttpEnum.HTTP_200.getMensagem(),r));}
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_RELIQUIA_INVALIDA","Selecione apenas o ID de uma reliquia oficial.");}
}
