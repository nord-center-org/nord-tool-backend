package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.controller.read.WilddrawMercadorRegionalController;
import br.com.nord_tool_backend.exception.NaoAutenticadoException;
import br.com.nord_tool_backend.handler.GlobalExceptionHandler;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import br.com.nord_tool_backend.service.AutorizacaoService;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Guarda de contrato HTTP, autorização e limites da fronteira do servidor. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawMercadorRegionalControllerGuardTest {
    private static final String ROTA="/api/v1/nord-tool/games/wilddraw-progressao/loja/regionais/cotacao";
    private final ObjectMapper json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
    @Test void quintoFlagEhObrigatorio(){
        String[] flags={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.loja.habilitada","wilddraw.mercadores.habilitada"};
        for(int mask=0;mask<32;mask++){
            var runner=new ApplicationContextRunner().withUserConfiguration(WilddrawLojaOficialConfig.class,WilddrawMercadorRegionalController.class)
                .withBean(ObjectMapper.class,()->json).withBean(NamedParameterJdbcTemplate.class,()->mock(NamedParameterJdbcTemplate.class)).withBean(TransactionTemplate.class,()->mock(TransactionTemplate.class)).withBean(AutorizacaoService.class,()->mock(AutorizacaoService.class))
                .withBean(WilddrawSaveDados.class,()->mock(WilddrawSaveDados.class)).withBean(WilddrawEconomiaDados.class,()->mock(WilddrawEconomiaDados.class)).withBean(WilddrawEconomiaProgressaoDados.class,()->mock(WilddrawEconomiaProgressaoDados.class)).withBean(WilddrawCatalogoEconomiaV2.class,()->new WilddrawCatalogoEconomiaV2(json,"scripts/wilddraw-catalogo-economia-v2.json"));
            for(int i=0;i<5;i++)if((mask&(1<<i))!=0)runner=runner.withPropertyValues(flags[i]+"=true");final boolean ativo=mask==31;
            runner.run(ctx->{assertNull(ctx.getStartupFailure());assertEquals(ativo,!ctx.getBeansOfType(WilddrawMercadorRegionalController.class).isEmpty());});
        }
    }
    @Test void cotacaoPrivadaSemCache()throws Exception{
        var s=mock(WilddrawLojaOficialServico.class);var mvc=standaloneSetup(new WilddrawMercadorRegionalController(s)).setControllerAdvice(new GlobalExceptionHandler(org.mockito.Mockito.mock(br.com.nord_tool_backend.service.ErroMonitoradoService.class))).build();
        when(s.cotarRegionais()).thenReturn(new WilddrawLojaOficialServico.CotacaoRegional("loja-regional-v1","2026-12-28",1,200,0,true,true,List.of(new WilddrawLojaOficialServico.OfertaRegional("manto-espinheiro","jardim",176,1,1,true,true))));
        mvc.perform(get(ROTA)).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.body.ofertas[0].preco").value(176));
        when(s.cotarRegionais()).thenThrow(new NaoAutenticadoException("Sessao ausente"));mvc.perform(get(ROTA)).andExpect(status().isUnauthorized());
    }
}
