package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.NordHttpEnum;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.service.impl.WilddrawSaveServico;
import br.com.nord_tool_backend.service.impl.WilddrawSaveServico.*;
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

/** Opt-in somente apos migracao revisada. Nenhuma operacao aceita id de usuario, saldo ou ranking. */
@RestController
@RequiredArgsConstructor
@ConditionalOnProperty(name="wilddraw.save.habilitado",havingValue="true")
@RequestMapping("/api/v1/nord-tool/games/wilddraw-save")
public class WilddrawSaveReadController {
    private static final int MAX_TRANSPORTE=1_050_000,MAX_PROFUNDIDADE=24,MAX_TOKENS=300_000;
    private static final long MAX_REVISAO=9007199254740991L;
    private final WilddrawSaveServico save;
    private final ObjectMapper json;

    @GetMapping
    public ResponseEntity<ApiResponseBody<Visao>> consultar(){
        return resposta(true,save.ler());
    }

    private JsonNode ler(HttpServletRequest req,int limite,String... campos)throws IOException{
        if(req.getContentLengthLong()>limite)throw invalido();
        byte[] bytes=req.getInputStream().readNBytes(limite+1);
        if(bytes.length==0||bytes.length>limite)throw invalido();
        try {
            // Limites antes da materializacao da arvore; inclusive JSON adversarial aninhado.
            try(JsonParser p=json.reader().with(tools.jackson.core.StreamReadFeature.STRICT_DUPLICATE_DETECTION).createParser(bytes)){

                int profundidade=0,tokens=0;
                for(JsonToken t=p.nextToken();t!=null;t=p.nextToken()){
                    if(++tokens>MAX_TOKENS)throw invalido();
                    if(t.isStructStart()&&++profundidade>MAX_PROFUNDIDADE)throw invalido();
                    if(t.isStructEnd())profundidade--;
                }
            }
            JsonNode n=json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(bytes);
            if(n==null||!n.isObject()||n.size()!=campos.length)throw invalido();
            for(String campo:campos)if(!n.has(campo))throw invalido();
            return n;
        }catch(tools.jackson.core.JacksonException ex){throw invalido();}
    }

    private static <T> ResponseEntity<ApiResponseBody<T>> resposta(boolean ok,T resultado){
        var status=ok?NordHttpEnum.HTTP_200:NordHttpEnum.HTTP_409;
        return ResponseEntity.status(status.getStatus()).cacheControl(CacheControl.noStore())
                .body(new ApiResponseBody<>(status,status.getMensagem(),resultado));
    }

    private static EntradaInvalidaException invalido(){
        return new EntradaInvalidaException("WILDDRAW_SAVE_INVALIDO","Operacao de save ou corpo invalido");
    }
}
