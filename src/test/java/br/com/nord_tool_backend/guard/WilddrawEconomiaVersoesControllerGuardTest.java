package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.controller.write.WilddrawEconomiaProgressaoV3Controller;
import br.com.nord_tool_backend.controller.read.WilddrawEconomiaProgressaoV3ReadController;
import br.com.nord_tool_backend.exception.ConflitoException;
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
class WilddrawEconomiaVersoesControllerGuardTest {
    private static final String ROTA="/api/v1/nord-tool/games/wilddraw-progressao-v3";
    private final ObjectMapper json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();

    @Test void rotaEBeansExigemQuatroFlags() {
        String[] flags={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.progressao-v3.habilitada"};
        for(int mask=0;mask<16;mask++){
            var runner=new ApplicationContextRunner().withUserConfiguration(WilddrawEconomiaV2Config.class,
                WilddrawEconomiaV3Config.class,WilddrawEconomiaProgressaoV3Controller.class)
                .withBean(ObjectMapper.class,()->json)
                .withBean(NamedParameterJdbcTemplate.class,()->mock(NamedParameterJdbcTemplate.class))
                .withBean(TransactionTemplate.class,()->mock(TransactionTemplate.class))
                .withBean(AutorizacaoService.class,()->mock(AutorizacaoService.class))
                .withBean(WilddrawSaveDados.class,()->mock(WilddrawSaveDados.class))
                .withBean(WilddrawEconomiaDados.class,()->mock(WilddrawEconomiaDados.class))
                .withBean(WilddrawEconomiaServico.class,()->mock(WilddrawEconomiaServico.class));
            for(int i=0;i<4;i++)if((mask&(1<<i))!=0)runner=runner.withPropertyValues(flags[i]+"=true");
            final boolean ativo=mask==15;
            runner.run(ctx->{assertNull(ctx.getStartupFailure());assertEquals(ativo,!ctx.getBeansOfType(WilddrawEconomiaVersoesServico.class).isEmpty());
                assertEquals(ativo,!ctx.getBeansOfType(WilddrawEconomiaProgressaoV3Controller.class).isEmpty());});
        }
    }
    @Test void wirePreservaVersaoECargaNaoAceitaAtributosDoCliente()throws Exception{
        var s=mock(WilddrawEconomiaVersoesServico.class);var eq=mock(WilddrawEconomiaEquipamentoServico.class);var base=mock(WilddrawEconomiaServico.class);
        var mvc=standaloneSetup(new WilddrawEconomiaProgressaoV3Controller(s,eq,base,json), new WilddrawEconomiaProgressaoV3ReadController(s,base)).setControllerAdvice(new GlobalExceptionHandler(org.mockito.Mockito.mock(br.com.nord_tool_backend.service.ErroMonitoradoService.class))).build();
        UUID id=UUID.randomUUID(),op=UUID.randomUUID(),lease=UUID.randomUUID();
        var t2=new WilddrawEconomiaProgressaoServico.TicketV2(id,"campanha-loot-v2",99,102,"ABERTA",1,1,"jardim",false,Map.of("arco","arco-freixo"),473);
        var t3=new WilddrawEconomiaProgressaoV3Servico.TicketV3(id,"campanha-aprimorada-v3",99,102,"ABERTA",1,1,"jardim",false,
            Map.of("arco",new WilddrawReforcoOficialDados.Peca("arco-freixo",5,null,Arrays.asList(null,null,null))),473);
        when(s.aberta()).thenReturn(t2,t3);
        mvc.perform(get(ROTA+"/partidas/aberta")).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"))
            .andExpect(jsonPath("$.body.versao").value("campanha-loot-v2")).andExpect(jsonPath("$.body.carga.arco").value("arco-freixo"));
        mvc.perform(get(ROTA+"/partidas/aberta")).andExpect(status().isOk()).andExpect(jsonPath("$.body.versao").value("campanha-aprimorada-v3"))
            .andExpect(jsonPath("$.body.carga.arco.nivel").value(5)).andExpect(jsonPath("$.body.idLease").doesNotExist());
        var n=json.createObjectNode().put("idOperacao",op.toString()).put("idLease",lease.toString()).put("epoch",1).put("capitulo",1);
        for(String campo:List.of("versao","carga","nivel","xp","moedas","idUsuario","sementeCombate")){
            mvc.perform(post(ROTA+"/partidas").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(n.deepCopy().put(campo,1))))
              .andExpect(status().isBadRequest());
        }
        when(s.emitir(op,lease,1,1)).thenReturn(t2);
        mvc.perform(post(ROTA+"/partidas").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(n)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.body.versao").value("campanha-loot-v2"));
        when(s.consultar(id)).thenThrow(new ConflitoException("WILDDRAW_ECONOMIA_CONFLITO","Versao incompativel."));
        var cmd=json.createObjectNode().put("idLease",lease.toString()).put("epoch",2).put("confirmar",true);
        mvc.perform(post(ROTA+"/partidas/"+id+"/transferir").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(cmd)))
            .andExpect(status().isConflict());
        verify(s,times(2)).aberta();verify(s).emitir(op,lease,1,1);verify(s).consultar(id);verifyNoMoreInteractions(s);verifyNoInteractions(eq,base);
    }
}
