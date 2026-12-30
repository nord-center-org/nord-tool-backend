package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.controller.write.WilddrawOficinaOficialController;
import br.com.nord_tool_backend.controller.read.WilddrawOficinaOficialReadController;
import br.com.nord_tool_backend.exception.NaoAutenticadoException;
import br.com.nord_tool_backend.handler.GlobalExceptionHandler;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import br.com.nord_tool_backend.service.AutorizacaoService;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.http.MediaType;
import java.time.LocalDate;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Guarda de contrato HTTP, autorização e limites da fronteira do servidor. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawOficinaOficialControllerGuardTest {
    private static final String ROTA="/api/v1/nord-tool/games/wilddraw-progressao/oficina";
    private final ObjectMapper json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();private final WilddrawOficinaOficialServico service=mock(WilddrawOficinaOficialServico.class);
    private final org.springframework.test.web.servlet.MockMvc mvc=standaloneSetup(new WilddrawOficinaOficialController(service,json), new WilddrawOficinaOficialReadController(service,json)).setControllerAdvice(new GlobalExceptionHandler(org.mockito.Mockito.mock(br.com.nord_tool_backend.service.ErroMonitoradoService.class))).build();
    @Test void gateExigeCincoFlags(){
        String[] flags={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.loja.habilitada","wilddraw.oficina.habilitada"};
        for(int mask=0;mask<32;mask++){
            var runner=new ApplicationContextRunner().withUserConfiguration(WilddrawOficinaOficialConfig.class,WilddrawOficinaOficialController.class)
                .withBean(ObjectMapper.class,()->json).withBean(NamedParameterJdbcTemplate.class,()->mock(NamedParameterJdbcTemplate.class)).withBean(TransactionTemplate.class,()->mock(TransactionTemplate.class)).withBean(AutorizacaoService.class,()->mock(AutorizacaoService.class))
                .withBean(WilddrawSaveDados.class,()->mock(WilddrawSaveDados.class)).withBean(WilddrawEconomiaDados.class,()->mock(WilddrawEconomiaDados.class)).withBean(WilddrawEconomiaProgressaoDados.class,()->mock(WilddrawEconomiaProgressaoDados.class)).withBean(WilddrawCatalogoEconomiaV2.class,()->new WilddrawCatalogoEconomiaV2(json,"scripts/wilddraw-catalogo-economia-v2.json"));
            for(int i=0;i<5;i++)if((mask&(1<<i))!=0)runner=runner.withPropertyValues(flags[i]+"=true");final boolean ativo=mask==31;
            runner.run(ctx->{assertNull(ctx.getStartupFailure());assertEquals(ativo,!ctx.getBeansOfType(WilddrawOficinaOficialServico.class).isEmpty());assertEquals(ativo,!ctx.getBeansOfType(WilddrawOficinaOficialController.class).isEmpty());});
        }
    }
    @Test void pedidoNaoAceitaPrecoSaldoContaOuDuplicata()throws Exception{
        var p=json.createObjectNode().put("idOperacao",UUID.randomUUID().toString()).put("versao","oficina-base-v1").put("dia","2026-12-28").put("acao","FORJAR").put("produto","arco-freixo").put("revisaoBase",0);
        for(String k:List.of("preco","moedas","diamantes","usuario","item","desconto"))mvc.perform(post(ROTA+"/operacoes").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(p.deepCopy().put(k,0)))).andExpect(status().isBadRequest());
        mvc.perform(post(ROTA+"/operacoes").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(p).replace("\"revisaoBase\":0","\"revisaoBase\":0,\"revisaoBase\":1"))).andExpect(status().isBadRequest());
        mvc.perform(post(ROTA+"/operacoes").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(p)+"{}")).andExpect(status().isBadRequest());
        mvc.perform(post(ROTA+"/operacoes").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(p.deepCopy().put("dia","2026-02-30")))).andExpect(status().isBadRequest());verifyNoInteractions(service);
    }
    @Test void consultaOperacaoEAbandonoSemCache()throws Exception{
        UUID op=UUID.randomUUID();var dia=LocalDate.parse("2026-12-28");var recibo=new WilddrawOficinaOficialServico.Recibo(op,"oficina-base-v1",dia.toString(),"FORJAR","arco-freixo",3,false,4L,10L,0L,0,0,0,null,"forja:"+op,"BOLSA",false);
        when(service.executar(op,"oficina-base-v1",dia,"FORJAR","arco-freixo",3)).thenReturn(recibo);when(service.consultar(op)).thenReturn(recibo);when(service.abandonar(op,"oficina-base-v1",dia,"FORJAR","arco-freixo",3)).thenReturn(recibo);
        var p=json.createObjectNode().put("idOperacao",op.toString()).put("versao","oficina-base-v1").put("dia",dia.toString()).put("acao","FORJAR").put("produto","arco-freixo").put("revisaoBase",3);
        mvc.perform(post(ROTA+"/operacoes").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(p))).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.body.item").value("forja:"+op));
        mvc.perform(get(ROTA+"/operacoes/"+op)).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"));
        mvc.perform(get(ROTA+"/operacoes/"+UUID.randomUUID())).andExpect(status().isOk()).andExpect(jsonPath("$.body").doesNotExist());
        mvc.perform(post(ROTA+"/abandonos").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(p))).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"));
        when(service.cotar()).thenThrow(new NaoAutenticadoException("Sessao ausente"));mvc.perform(get(ROTA+"/cotacao")).andExpect(status().isUnauthorized());
    }
}