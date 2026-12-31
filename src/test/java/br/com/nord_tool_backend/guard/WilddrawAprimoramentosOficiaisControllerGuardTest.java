package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.controller.write.WilddrawAprimoramentosOficiaisController;
import br.com.nord_tool_backend.controller.read.WilddrawAprimoramentosOficiaisReadController;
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
class WilddrawAprimoramentosOficiaisControllerGuardTest {
    private static final String ROTA="/api/v1/nord-tool/games/wilddraw-progressao-v3/aprimoramentos";
    private final ObjectMapper json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
    @Test void gatedComCincoFlagsERecuperacaoSemEmissao() {
        String[] flags={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.progressao-v3.habilitada","wilddraw.aprimoramentos.habilitada"};
        for(int mask=0;mask<32;mask++){
            var runner=new ApplicationContextRunner().withUserConfiguration(WilddrawAprimoramentosOficiaisConfig.class,WilddrawAprimoramentosOficiaisController.class)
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
            runner.run(ctx->{assertNull(ctx.getStartupFailure());assertEquals(ativo,!ctx.getBeansOfType(WilddrawAprimoramentosOficiaisServico.class).isEmpty());
                assertEquals(ativo,!ctx.getBeansOfType(WilddrawAprimoramentosOficiaisController.class).isEmpty());});
        }
    }
    @Test void contratoEstritoERecuperacao() throws Exception {
        var s=mock(WilddrawAprimoramentosOficiaisServico.class);
        var mvc=standaloneSetup(new WilddrawAprimoramentosOficiaisController(s,json), new WilddrawAprimoramentosOficiaisReadController(s,json)).setControllerAdvice(new GlobalExceptionHandler(org.mockito.Mockito.mock(br.com.nord_tool_backend.service.ErroMonitoradoService.class))).build();
        UUID op=UUID.randomUUID();String item="inicio:gibao-couro";
        var oferta=new WilddrawAprimoramentosOficiaisServico.Oferta(item,"gibao-couro",2,null,Collections.singletonList(null),Set.of("vitalidade","bastiao"),100,3,true);
        when(s.cotar()).thenReturn(new WilddrawAprimoramentosOficiaisServico.Cotacao("aprimoramento-v1",4,200,10,true,Map.of("esmeralda",1),List.of(oferta)));
        var recibo=new WilddrawAprimoramentosOficiaisServico.Recibo(op,"aprimoramento-v1",item,0,"esmeralda","GEMA",2,4,false,"gibao-couro",0,5L,200L,10L,0,false);
        when(s.executar(op,"aprimoramento-v1",item,0,"esmeralda","GEMA",2,4)).thenReturn(recibo);
        when(s.consultar(op)).thenReturn(recibo);
        mvc.perform(get(ROTA+"/cotacao")).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.body.estoque.esmeralda").value(1));
        var n=json.createObjectNode().put("idOperacao",op.toString()).put("versao","aprimoramento-v1").put("item",item).put("encaixe",0).put("efeito","esmeralda").put("moeda","GEMA").put("nivelBase",2).put("revisaoBase",4);
        for(String campo:List.of("estoque","moedas","diamantes","idUsuario","ficha","carga","gemas","preco")){
            mvc.perform(post(ROTA+"/operacoes").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(n.deepCopy().put(campo,1)))).andExpect(status().isBadRequest());
        }
        for(int slot:List.of(-2,3,100)){
            mvc.perform(post(ROTA+"/operacoes").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(n.deepCopy().put("encaixe",slot)))).andExpect(status().isBadRequest());
        }
        mvc.perform(post(ROTA+"/operacoes").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(n))).andExpect(status().isOk()).andExpect(jsonPath("$.body.gemas").value(0));
        mvc.perform(get(ROTA+"/operacoes/"+op)).andExpect(status().isOk()).andExpect(jsonPath("$.body.efeito").value("esmeralda"));
        mvc.perform(post(ROTA+"/abandonos").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(n))).andExpect(status().isOk());
        verify(s).cotar();verify(s).executar(op,"aprimoramento-v1",item,0,"esmeralda","GEMA",2,4);verify(s).consultar(op);verify(s).abandonar(op,"aprimoramento-v1",item,0,"esmeralda","GEMA",2,4);verifyNoMoreInteractions(s);
    }
}
