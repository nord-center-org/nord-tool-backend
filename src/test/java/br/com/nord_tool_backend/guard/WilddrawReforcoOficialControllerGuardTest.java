package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.controller.write.WilddrawReforcoOficialController;
import br.com.nord_tool_backend.controller.read.WilddrawReforcoOficialReadController;
import br.com.nord_tool_backend.handler.GlobalExceptionHandler;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.http.MediaType;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Guarda de contrato HTTP, autorização e limites da fronteira do servidor. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawReforcoOficialControllerGuardTest {
    private static final String ROTA="/api/v1/nord-tool/games/wilddraw-progressao-v3/reforco";
    private final ObjectMapper json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
    @Test void gatedComCincoFlagsERecuperacaoSemEmissao() {
        String[] flags={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.progressao-v3.habilitada","wilddraw.reforco.habilitada"};
        for(int mask=0;mask<32;mask++){
            var runner=new ApplicationContextRunner().withUserConfiguration(WilddrawReforcoOficialConfig.class,WilddrawReforcoOficialController.class)
                .withBean(ObjectMapper.class,()->json)
                .withBean(NamedParameterJdbcTemplate.class,()->mock(NamedParameterJdbcTemplate.class))
                .withBean(TransactionTemplate.class,()->mock(TransactionTemplate.class))
                .withBean(AutorizacaoService.class,()->mock(AutorizacaoService.class))
                .withBean(WilddrawSaveDados.class,()->mock(WilddrawSaveDados.class))
                .withBean(WilddrawEconomiaDados.class,()->mock(WilddrawEconomiaDados.class))
                .withBean(WilddrawEconomiaProgressaoDados.class,()->mock(WilddrawEconomiaProgressaoDados.class))
                .withBean(WilddrawCatalogoEconomiaV3.class,()->new WilddrawCatalogoEconomiaV3(json,"scripts/wilddraw-catalogo-economia-v3.json"));
            for(int i=0;i<5;i++)if((mask&(1<<i))!=0)runner=runner.withPropertyValues(flags[i]+"=true");
            final boolean ativo=mask==31;
            runner.run(ctx->{assertNull(ctx.getStartupFailure());assertEquals(ativo,!ctx.getBeansOfType(WilddrawReforcoOficialServico.class).isEmpty());
                assertEquals(ativo,!ctx.getBeansOfType(WilddrawReforcoOficialController.class).isEmpty());});
        }
    }
    @Test void contratoEstritoERecuperacao() throws Exception {
        var s=mock(WilddrawReforcoOficialServico.class);
        var mvc=standaloneSetup(new WilddrawReforcoOficialController(s,json), new WilddrawReforcoOficialReadController(s,json)).setControllerAdvice(new GlobalExceptionHandler(org.mockito.Mockito.mock(br.com.nord_tool_backend.service.ErroMonitoradoService.class))).build();
        UUID op=UUID.randomUUID();String item="inicio:arco-freixo";
        var oferta=new WilddrawReforcoOficialServico.Oferta(item,"arco-freixo",0,50,2,true);
        when(s.cotar()).thenReturn(new WilddrawReforcoOficialServico.Cotacao("reforco-v1",4,200,10,true,List.of(oferta)));
        var recibo=new WilddrawReforcoOficialServico.Recibo(op,"reforco-v1",item,"MOEDAS",0,4,false,"arco-freixo",1,50,5L,150L,10L,false);
        when(s.executar(op,"reforco-v1",item,"MOEDAS",0,4)).thenReturn(recibo);
        when(s.consultar(op)).thenReturn(recibo);
        mvc.perform(get(ROTA+"/cotacao")).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.body.itens[0].nivel").value(0));
        var n=json.createObjectNode().put("idOperacao",op.toString()).put("versao","reforco-v1").put("item",item).put("moeda","MOEDAS").put("nivelBase",0).put("revisaoBase",4);
        for(String campo:List.of("preco","moedas","diamantes","nivel","idUsuario","ficha","carga")){
            mvc.perform(post(ROTA+"/operacoes").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(n.deepCopy().put(campo,1)))).andExpect(status().isBadRequest());
        }
        for(int nivel:List.of(-1,5,100)){
            mvc.perform(post(ROTA+"/operacoes").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(n.deepCopy().put("nivelBase",nivel)))).andExpect(status().isBadRequest());
        }
        mvc.perform(post(ROTA+"/operacoes").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(n))).andExpect(status().isOk()).andExpect(jsonPath("$.body.nivel").value(1));
        mvc.perform(get(ROTA+"/operacoes/"+op)).andExpect(status().isOk()).andExpect(jsonPath("$.body.preco").value(50));
        mvc.perform(post(ROTA+"/abandonos").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(n))).andExpect(status().isOk());
        verify(s).cotar();verify(s).executar(op,"reforco-v1",item,"MOEDAS",0,4);verify(s).consultar(op);verify(s).abandonar(op,"reforco-v1",item,"MOEDAS",0,4);verifyNoMoreInteractions(s);
    }
}
