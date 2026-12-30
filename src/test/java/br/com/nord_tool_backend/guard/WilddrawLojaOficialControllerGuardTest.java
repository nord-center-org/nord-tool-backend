package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.controller.write.WilddrawLojaOficialController;
import br.com.nord_tool_backend.controller.read.WilddrawLojaOficialReadController;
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
class WilddrawLojaOficialControllerGuardTest {
    private static final String ROTA="/api/v1/nord-tool/games/wilddraw-progressao/loja";
    private final ObjectMapper json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();private final WilddrawLojaOficialServico service=mock(WilddrawLojaOficialServico.class);
    private final org.springframework.test.web.servlet.MockMvc mvc=standaloneSetup(new WilddrawLojaOficialController(service,json), new WilddrawLojaOficialReadController(service,json)).setControllerAdvice(new GlobalExceptionHandler(org.mockito.Mockito.mock(br.com.nord_tool_backend.service.ErroMonitoradoService.class))).build();
    @Test void gateExigeQuatroFlags(){
        String[] flags={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.loja.habilitada"};
        for(int mask=0;mask<16;mask++){
            var runner=new ApplicationContextRunner().withUserConfiguration(WilddrawLojaOficialConfig.class,WilddrawLojaOficialController.class)
                .withBean(ObjectMapper.class,()->json).withBean(NamedParameterJdbcTemplate.class,()->mock(NamedParameterJdbcTemplate.class)).withBean(TransactionTemplate.class,()->mock(TransactionTemplate.class)).withBean(AutorizacaoService.class,()->mock(AutorizacaoService.class))
                .withBean(WilddrawSaveDados.class,()->mock(WilddrawSaveDados.class)).withBean(WilddrawEconomiaDados.class,()->mock(WilddrawEconomiaDados.class)).withBean(WilddrawEconomiaProgressaoDados.class,()->mock(WilddrawEconomiaProgressaoDados.class)).withBean(WilddrawCatalogoEconomiaV2.class,()->new WilddrawCatalogoEconomiaV2(json,"scripts/wilddraw-catalogo-economia-v2.json"));
            for(int i=0;i<4;i++)if((mask&(1<<i))!=0)runner=runner.withPropertyValues(flags[i]+"=true");final boolean ativo=mask==15;
            runner.run(ctx->{assertNull(ctx.getStartupFailure());assertEquals(ativo,!ctx.getBeansOfType(WilddrawLojaOficialServico.class).isEmpty());assertEquals(ativo,!ctx.getBeansOfType(WilddrawLojaOficialController.class).isEmpty());});
        }
    }
    @Test void pedidoNaoAceitaPrecoSaldoContaOuDuplicata()throws Exception{
        var p=json.createObjectNode().put("idOperacao",UUID.randomUUID().toString()).put("versao","loja-base-v1").put("dia","2026-12-28").put("produto","arco-freixo").put("revisaoBase",0);
        for(String k:List.of("preco","moedas","diamantes","usuario","item","desconto"))mvc.perform(post(ROTA+"/compras").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(p.deepCopy().put(k,0)))).andExpect(status().isBadRequest());
        mvc.perform(post(ROTA+"/compras").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(p).replace("\"revisaoBase\":0","\"revisaoBase\":0,\"revisaoBase\":1"))).andExpect(status().isBadRequest());
        mvc.perform(post(ROTA+"/compras").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(p)+"{}")).andExpect(status().isBadRequest());
        mvc.perform(post(ROTA+"/compras").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(p.deepCopy().put("dia","2026-02-30")))).andExpect(status().isBadRequest());verifyNoInteractions(service);
    }
    @Test void consultaECompraPrivadasSemCache()throws Exception{
        UUID op=UUID.randomUUID();var dia=LocalDate.parse("2026-12-28");var recibo=new WilddrawLojaOficialServico.Recibo(op,"loja-base-v1",dia.toString(),"arco-freixo","compra:"+op,"BOLSA",90,0,1,10,0,2,false);
        when(service.comprar(op,"loja-base-v1",dia,"arco-freixo",0)).thenReturn(recibo);when(service.consultar(op)).thenReturn(recibo);
        var p=json.createObjectNode().put("idOperacao",op.toString()).put("versao","loja-base-v1").put("dia",dia.toString()).put("produto","arco-freixo").put("revisaoBase",0);
        mvc.perform(post(ROTA+"/compras").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(p))).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.body.preco").value(90));
        mvc.perform(get(ROTA+"/operacoes/"+op)).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"));
        mvc.perform(get(ROTA+"/operacoes/"+UUID.randomUUID())).andExpect(status().isOk()).andExpect(jsonPath("$.body").doesNotExist());
        when(service.abandonar(op,"loja-base-v1",dia,"arco-freixo",0)).thenReturn(new WilddrawLojaOficialServico.Abandono(op,"loja-base-v1",dia.toString(),"arco-freixo",0,null));
        mvc.perform(post(ROTA+"/abandonos").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(p))).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.body.operacao").value(op.toString()));
        mvc.perform(post(ROTA+"/abandonos").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(p.deepCopy().put("moedas",500)))).andExpect(status().isBadRequest());
        when(service.cotar()).thenThrow(new NaoAutenticadoException("Sessao ausente"));mvc.perform(get(ROTA+"/cotacao")).andExpect(status().isUnauthorized());
    }
}
