package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.NordHttpEnum;
import br.com.nord_tool_backend.service.impl.WilddrawLojaOficialServico;
import br.com.nord_tool_backend.service.impl.WilddrawLojaOficialServico.CotacaoRegional;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@ConditionalOnProperty(name={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.loja.habilitada","wilddraw.mercadores.habilitada"},havingValue="true")
@RequestMapping("/api/v1/nord-tool/games/wilddraw-progressao/loja/regionais")
public class WilddrawMercadorRegionalController {
    private final WilddrawLojaOficialServico servico;
    @GetMapping("/cotacao")public ResponseEntity<ApiResponseBody<CotacaoRegional>> cotar(){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ApiResponseBody<>(NordHttpEnum.HTTP_200,NordHttpEnum.HTTP_200.getMensagem(),servico.cotarRegionais()));}
}
