package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.NordHttpEnum;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import org.springframework.core.env.Environment;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.LinkedHashMap;
import java.util.Map;

/** Descoberta de rotas para o cliente autenticado. Nao habilita nenhuma
 * funcionalidade, nao consulta nem altera carteira e nao retorna configuracoes privadas. */
@RestController
@RequestMapping("/api/v1/nord-tool/games/wilddraw-capacidades")
public class WilddrawCapacidadesController {
    private final AutorizacaoService auth;
    private final Environment ambiente;

    public WilddrawCapacidadesController(AutorizacaoService auth, Environment ambiente) {
        this.auth=auth;this.ambiente=ambiente;
    }

    @GetMapping
    public ResponseEntity<ApiResponseBody<Map<String,Boolean>>> consultar() {
        auth.exigir(Modulo.GAMES,Acao.LEITURA);
        boolean save=ativo("save.habilitado");
        boolean campanha=save&&ativo("economia.habilitada")&&ativo("progressao.habilitada");
        boolean versoes=campanha&&ativo("progressao-v3.habilitada");
        boolean competicao=ativo("competicao-v2.habilitada");
        boolean loja=campanha&&ativo("loja.habilitada");
        boolean oficina=loja&&ativo("oficina.habilitada");
        boolean v4=versoes&&competicao&&ativo("progressao-v4.habilitada");
        Map<String,Boolean> r=new LinkedHashMap<>();
        r.put("save",save);
        if(save&&ativo("save-metadados.habilitado"))r.put("metadados",true);
        r.put("campanha",campanha);
        r.put("versoes",versoes);
        r.put("emitir",campanha&&(!versoes||ativo("progressao-v3.emissao-habilitada")));
        r.put("loja",loja);
        r.put("mercadores",loja&&ativo("mercadores.habilitada"));
        r.put("oficina",oficina);
        r.put("descarte",oficina&&ativo("mercadores.habilitada")&&ativo("descarte.habilitada"));
        r.put("reforco",versoes&&ativo("reforco.habilitada"));
        r.put("forjaRegional",versoes&&ativo("forja-regional.habilitada"));
        r.put("aprimoramento",versoes&&ativo("aprimoramentos.habilitada"));
        r.put("reliquia",v4);
        r.put("competicao",competicao);
        if(campanha&&ativo("comercio.habilitado")&&ativo("sala-reserva.habilitada"))r.put("comercio",true);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                new ApiResponseBody<>(NordHttpEnum.HTTP_200,NordHttpEnum.HTTP_200.getMensagem(),r));
    }

    private boolean ativo(String chave) {
        return "true".equalsIgnoreCase(ambiente.getProperty("wilddraw."+chave));
    }
}
