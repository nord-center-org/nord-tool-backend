package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.NordHttpEnum;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.service.impl.WilddrawSaveMetadadosServico;
import br.com.nord_tool_backend.service.impl.WilddrawSaveMetadadosServico.*;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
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
@ConditionalOnProperty(name={"wilddraw.save.habilitado","wilddraw.save-metadados.habilitado"},havingValue="true")
@RequestMapping("/api/v1/nord-tool/games/wilddraw-save/metadados")
public class WilddrawSaveMetadadosController {
    private static final int LIMITE=1_050_000;
    private final WilddrawSaveMetadadosServico save;
    private final ObjectMapper json;
    @GetMapping public ResponseEntity<ApiResponseBody<Visao>> ler(){return resposta(true,save.ler());}
    @PutMapping(consumes="application/json")
    public ResponseEntity<ApiResponseBody<Resultado>> salvar(HttpServletRequest request)throws IOException{
        if(request.getContentLengthLong()>LIMITE)throw invalido();
        byte[] bytes=request.getInputStream().readNBytes(LIMITE+1);
        if(bytes.length==0||bytes.length>LIMITE)throw invalido();
        try{
            try(JsonParser p=json.reader().with(tools.jackson.core.StreamReadFeature.STRICT_DUPLICATE_DETECTION).createParser(bytes)){

                int profundidade=0,tokens=0;
                for(JsonToken t=p.nextToken();t!=null;t=p.nextToken()){
                    if(++tokens>300_000)throw invalido();
                    if(t.isStructStart()&&++profundidade>24)throw invalido();
                    if(t.isStructEnd())profundidade--;
                }
            }
            JsonNode n=json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(bytes);
            if(n==null||!n.isObject()||n.size()!=3||!n.has("idOperacao")||!n.has("revisaoBase")||!n.has("snapshot"))throw invalido();
            var id=n.get("idOperacao");var base=n.get("revisaoBase");
            if(!id.isTextual()||!id.textValue().matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
                    ||!base.isIntegralNumber()||!base.canConvertToLong()||base.longValue()<0||base.longValue()>=9007199254740991L)throw invalido();
            Resultado r=save.salvar(UUID.fromString(id.textValue()),base.longValue(),n.get("snapshot"));
            return resposta("salvo".equals(r.getSituacao()),r);
        }catch(tools.jackson.core.JacksonException e){throw invalido();}
    }
    private static <T> ResponseEntity<ApiResponseBody<T>> resposta(boolean ok,T resultado){
        var s=ok?NordHttpEnum.HTTP_200:NordHttpEnum.HTTP_409;
        return ResponseEntity.status(s.getStatus()).cacheControl(CacheControl.noStore()).body(new ApiResponseBody<>(s,s.getMensagem(),resultado));
    }
    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_METADADOS_INVALIDOS","Metadados ou corpo invalido");}
}