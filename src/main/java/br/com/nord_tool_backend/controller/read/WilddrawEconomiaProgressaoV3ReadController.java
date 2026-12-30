package br.com.nord_tool_backend.controller.read;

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
public class WilddrawEconomiaProgressaoV3ReadController {
    private static final long MAX_REV=9007199254740991L;
    private static final int MAX_BODY=950000;
    private final WilddrawEconomiaVersoesServico servico;
    private final WilddrawEconomiaEquipamentoServico equipamento;
    private final WilddrawEconomiaServico base;
    private final ObjectMapper json;
    public WilddrawEconomiaProgressaoV3ReadController(WilddrawEconomiaVersoesServico servico,@Qualifier("wilddrawEquipamentoV3") WilddrawEconomiaEquipamentoServico equipamento,WilddrawEconomiaServico base,ObjectMapper json){
        this.servico=servico;this.equipamento=equipamento;this.base=base;this.json=json;
    }

    @GetMapping("/perfil") public ResponseEntity<ApiResponseBody<PerfilV2>> perfil(){return ok(servico.perfil());}

    @GetMapping("/partidas/aberta") public ResponseEntity<ApiResponseBody<Object>> aberta(){return ok(servico.aberta());}

    @GetMapping("/operacoes/{id}") public ResponseEntity<ApiResponseBody<Object>> operacao(@PathVariable("id")String id){return ok(servico.consultarOperacao(uuid(id)));}

    @GetMapping("/partidas/{id}") public ResponseEntity<ApiResponseBody<Object>> consultar(@PathVariable("id")String id){return ok(servico.consultar(uuid(id)));}

    @GetMapping("/partidas/{id}/recibo") public ResponseEntity<ApiResponseBody<Object>> recibo(@PathVariable("id")String id){return ok(servico.consultarRecibo(uuid(id)));}

    @GetMapping("/partidas/{id}/prefixo")
    public ResponseEntity<ApiResponseBody<WilddrawEconomiaServico.Prefixo>> prefixo(@PathVariable("id")String id){
        UUID p=uuid(id);servico.consultar(p);return ok(base.prefixo(p));
    }

    private static UUID uuid(JsonNode n,String k){return uuid(texto(n,k));}

    private static UUID uuid(String s){if(s==null||!s.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}"))throw invalido();return UUID.fromString(s);}

    private static <T> ResponseEntity<ApiResponseBody<T>> ok(T r){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ApiResponseBody<>(NordHttpEnum.HTTP_200,NordHttpEnum.HTTP_200.getMensagem(),r));}

    private static EntradaInvalidaException invalido(){return new EntradaInvalidaException("WILDDRAW_PROGRESSAO_INVALIDA","Operação ou corpo inválido.");}

    private static String texto(JsonNode n,String k){var v=n.get(k);if(v==null||!v.isTextual()||v.textValue().length()>180)throw invalido();return v.textValue();}
}
