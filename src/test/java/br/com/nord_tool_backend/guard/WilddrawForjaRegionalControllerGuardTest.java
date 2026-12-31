package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.controller.write.WilddrawForjaRegionalController;
import br.com.nord_tool_backend.controller.read.WilddrawForjaRegionalReadController;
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
class WilddrawForjaRegionalControllerGuardTest {
    private static final String ROTA="/api/v1/nord-tool/games/wilddraw-progressao-v3/forja-regional";
    private final ObjectMapper json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
    @Test void gatedComCincoFlagsERecuperacaoSemEmissao() {
        String[] flags={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.progressao-v3.habilitada","wilddraw.forja-regional.habilitada"};
        for(int mask=0;mask<32;mask++){
            var runner=new ApplicationContextRunner().withUserConfiguration(WilddrawForjaRegionalConfig.class,WilddrawForjaRegionalController.class)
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
            runner.run(ctx->{assertNull(ctx.getStartupFailure());assertEquals(ativo,!ctx.getBeansOfType(WilddrawForjaRegionalServico.class).isEmpty());
                assertEquals(ativo,!ctx.getBeansOfType(WilddrawForjaRegionalController.class).isEmpty());});
        }
    }
    @Test void contratoEstritoERecuperacao() throws Exception {
        var s=mock(WilddrawForjaRegionalServico.class);
        var mvc=standaloneSetup(new WilddrawForjaRegionalController(s,json), new WilddrawForjaRegionalReadController(s,json)).setControllerAdvice(new GlobalExceptionHandler(org.mockito.Mockito.mock(br.com.nord_tool_backend.service.ErroMonitoradoService.class))).build();
        UUID op=UUID.randomUUID();String bioma="jardim";
        var oferta=new WilddrawForjaRegionalServico.Oferta(bioma,"forjado-jardim",true,2,1,true);
        when(s.cotar()).thenReturn(new WilddrawForjaRegionalServico.Cotacao("forja-regional-v1",4,200,10,true,List.of(oferta)));
        var recibo=new WilddrawForjaRegionalServico.Recibo(op,"forja-regional-v1",bioma,4,false,"forjado-jardim","forja-regional:"+op,"BOLSA",0,0,5L,200L,10L,false);
        when(s.executar(op,"forja-regional-v1",bioma,4)).thenReturn(recibo);
        when(s.consultar(op)).thenReturn(recibo);
        mvc.perform(get(ROTA+"/cotacao")).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.body.receitas[0].fragmentos").value(2));
        var n=json.createObjectNode().put("idOperacao",op.toString()).put("versao","forja-regional-v1").put("bioma",bioma).put("revisaoBase",4);
        for(String campo:List.of("materiais","moedas","diamantes","idUsuario","ficha","carga","item")){
            mvc.perform(post(ROTA+"/operacoes").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(n.deepCopy().put(campo,1)))).andExpect(status().isBadRequest());
        }
        for(long rev:List.of(-1L,9007199254740991L)){
            mvc.perform(post(ROTA+"/operacoes").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(n.deepCopy().put("revisaoBase",rev)))).andExpect(status().isBadRequest());
        }
        mvc.perform(post(ROTA+"/operacoes").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(n))).andExpect(status().isOk()).andExpect(jsonPath("$.body.ficha").value("forjado-jardim"));
        mvc.perform(get(ROTA+"/operacoes/"+op)).andExpect(status().isOk()).andExpect(jsonPath("$.body.item").value("forja-regional:"+op));
        mvc.perform(post(ROTA+"/abandonos").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(n))).andExpect(status().isOk());
        verify(s).cotar();verify(s).executar(op,"forja-regional-v1",bioma,4);verify(s).consultar(op);verify(s).abandonar(op,"forja-regional-v1",bioma,4);verifyNoMoreInteractions(s);
    }
}
