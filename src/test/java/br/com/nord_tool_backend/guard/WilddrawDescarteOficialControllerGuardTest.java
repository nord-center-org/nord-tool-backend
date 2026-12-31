package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.controller.write.WilddrawDescarteOficialController;
import br.com.nord_tool_backend.controller.read.WilddrawDescarteOficialReadController;
import br.com.nord_tool_backend.exception.NaoAutenticadoException;
import br.com.nord_tool_backend.handler.GlobalExceptionHandler;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import br.com.nord_tool_backend.service.AutorizacaoService;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Guarda de contrato HTTP, autorização e limites da fronteira do servidor. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawDescarteOficialControllerGuardTest {
    private static final String ROTA="/api/v1/nord-tool/games/wilddraw-progressao/descarte";
    private final ObjectMapper json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
    @Test void todosSeteFlagsObrigatorios(){
        String[] flags={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.loja.habilitada","wilddraw.oficina.habilitada","wilddraw.mercadores.habilitada","wilddraw.descarte.habilitada"};
        for(int ausente=-1;ausente<flags.length;ausente++){
            var runner=new ApplicationContextRunner().withUserConfiguration(WilddrawDescarteOficialConfig.class,WilddrawDescarteOficialController.class)
                .withBean(ObjectMapper.class,()->json).withBean(NamedParameterJdbcTemplate.class,()->mock(NamedParameterJdbcTemplate.class)).withBean(TransactionTemplate.class,()->mock(TransactionTemplate.class)).withBean(AutorizacaoService.class,()->mock(AutorizacaoService.class))
                .withBean(WilddrawSaveDados.class,()->mock(WilddrawSaveDados.class)).withBean(WilddrawEconomiaDados.class,()->mock(WilddrawEconomiaDados.class)).withBean(WilddrawEconomiaProgressaoDados.class,()->mock(WilddrawEconomiaProgressaoDados.class)).withBean(WilddrawCatalogoEconomiaV2.class,()->new WilddrawCatalogoEconomiaV2(json,"scripts/wilddraw-catalogo-economia-v2.json"));
            for(int i=0;i<flags.length;i++)if(i!=ausente)runner=runner.withPropertyValues(flags[i]+"=true");final boolean ativo=ausente==-1;
            runner.run(ctx->{assertNull(ctx.getStartupFailure());assertEquals(ativo,!ctx.getBeansOfType(WilddrawDescarteOficialController.class).isEmpty());});
        }
    }
    @Test void corpoFechadoSemPrecoOuSaldoDeclarado()throws Exception{
        var s=mock(WilddrawDescarteOficialServico.class);var mvc=standaloneSetup(new WilddrawDescarteOficialController(s,json), new WilddrawDescarteOficialReadController(s,json)).setControllerAdvice(new GlobalExceptionHandler(org.mockito.Mockito.mock(br.com.nord_tool_backend.service.ErroMonitoradoService.class))).build();
        var id="compra:"+UUID.randomUUID();var op=UUID.randomUUID();
        var pedido=Map.of("idOperacao",op,"versao","descarte-v1","acao","VENDER","item",id,"revisaoBase",1);
        var alterado=new HashMap<String,Object>(pedido);alterado.put("credito",9000);
        mvc.perform(post(ROTA+"/operacoes").contentType("application/json").content(json.writeValueAsString(alterado))).andExpect(status().isBadRequest());
        mvc.perform(put(ROTA+"/favorito").contentType("application/json").content("{\"item\":\""+id+"\",\"favorito\":true,\"favorito\":false}")).andExpect(status().isBadRequest());
        verifyNoInteractions(s);
        when(s.cotar()).thenReturn(new WilddrawDescarteOficialServico.Cotacao("descarte-v1",1,200,0,true,List.of(),Map.of()));
        mvc.perform(get(ROTA+"/cotacao")).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"));
        when(s.cotar()).thenThrow(new NaoAutenticadoException("Sessao ausente"));mvc.perform(get(ROTA+"/cotacao")).andExpect(status().isUnauthorized());
        mvc.perform(post(ROTA+"/operacoes").contentType("application/json").content(json.writeValueAsString(pedido))).andExpect(status().isOk());verify(s).executar(op,"descarte-v1","VENDER",id,1);
    }
}
