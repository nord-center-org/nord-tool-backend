package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.controller.write.WilddrawEconomiaProgressaoController;
import br.com.nord_tool_backend.controller.read.WilddrawEconomiaProgressaoReadController;
import br.com.nord_tool_backend.controller.write.WilddrawSaveController;
import br.com.nord_tool_backend.controller.write.WilddrawEconomiaController;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.NaoAutenticadoException;
import br.com.nord_tool_backend.handler.GlobalExceptionHandler;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

/** Guarda de contrato HTTP, autorização e limites da fronteira do servidor. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawEconomiaProgressaoControllerGuardTest {
    private static final String ROTA="/api/v1/nord-tool/games/wilddraw-progressao";
    private final ObjectMapper json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
    private final WilddrawEconomiaProgressaoServico service=mock(WilddrawEconomiaProgressaoServico.class);
    private final WilddrawEconomiaEquipamentoServico equip=mock(WilddrawEconomiaEquipamentoServico.class);
    private final WilddrawEconomiaServico base=mock(WilddrawEconomiaServico.class);
    private final org.springframework.test.web.servlet.MockMvc mvc=standaloneSetup(new WilddrawEconomiaProgressaoController(service,equip,base,json), new WilddrawEconomiaProgressaoReadController(service,base))
        .setControllerAdvice(new GlobalExceptionHandler(org.mockito.Mockito.mock(br.com.nord_tool_backend.service.ErroMonitoradoService.class))).build();
    @Test void gateExigeTresFlagsInclusiveBeans(){
        String[] flags={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada"};
        for(int mask=0;mask<8;mask++){
            var runner=new ApplicationContextRunner().withUserConfiguration(WilddrawEconomiaV2Config.class,WilddrawEconomiaProgressaoController.class,WilddrawSaveServico.class,WilddrawSaveController.class,WilddrawEconomiaServico.class,WilddrawEconomiaController.class,WilddrawReplayEconomiaClient.class)
              .withBean(ObjectMapper.class,()->json).withBean(NamedParameterJdbcTemplate.class,()->mock(NamedParameterJdbcTemplate.class))
              .withBean(TransactionTemplate.class,()->mock(TransactionTemplate.class)).withBean(AutorizacaoService.class,()->mock(AutorizacaoService.class))
              .withBean(WilddrawSaveDados.class,()->mock(WilddrawSaveDados.class)).withBean(WilddrawEconomiaDados.class,()->mock(WilddrawEconomiaDados.class))
              ;
            for(int i=0;i<3;i++)if((mask&(1<<i))!=0)runner=runner.withPropertyValues(flags[i]+"=true");
            final boolean ativo=mask==7,saveAtivo=(mask&1)!=0,economiaAtiva=(mask&3)==3;
            runner.run(ctx->{
                assertNull(ctx.getStartupFailure());assertEquals(saveAtivo,!ctx.getBeansOfType(WilddrawSaveController.class).isEmpty());assertEquals(economiaAtiva,!ctx.getBeansOfType(WilddrawEconomiaController.class).isEmpty());assertEquals(ativo,!ctx.getBeansOfType(WilddrawEconomiaProgressaoController.class).isEmpty());
                assertEquals(ativo,!ctx.getBeansOfType(WilddrawEconomiaProgressaoServico.class).isEmpty());
                assertEquals(ativo,!ctx.getBeansOfType(WilddrawEconomiaEquipamentoServico.class).isEmpty());
            });
        }
    }
    @Test void recusaCamposAutoritativosDuplicadosEConfirmacaoAusente()throws Exception{
        UUID id=UUID.randomUUID(),lease=UUID.randomUUID(),op=UUID.randomUUID();
        var c=json.createObjectNode().put("idOperacao",op.toString()).put("idLease",lease.toString()).put("epoch",1).put("capitulo",1);
        for(String k:List.of("raiz","sementeCombate","bioma","carga","moedas","xpJornada","usuario","itens")){
            var invalid=c.deepCopy().put(k,1);mvc.perform(post(ROTA+"/partidas").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(invalid))).andExpect(status().isBadRequest());
        }
        mvc.perform(post(ROTA+"/partidas").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(c.deepCopy().put("capitulo",0)))).andExpect(status().isBadRequest());
        String dup=json.writeValueAsString(c).replace("\"capitulo\":1","\"capitulo\":1,\"capitulo\":2");
        mvc.perform(post(ROTA+"/partidas").contentType(MediaType.APPLICATION_JSON).content(dup)).andExpect(status().isBadRequest());
        mvc.perform(post(ROTA+"/partidas").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(c)+"{}")).andExpect(status().isBadRequest());
        for(String acao:List.of("transferir","cancelar")){
            var n=json.createObjectNode().put("idLease",lease.toString()).put("epoch",1).put("confirmar",false);
            mvc.perform(post(ROTA+"/partidas/"+id+"/"+acao).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(n))).andExpect(status().isBadRequest());
        }
        var liquidar=json.createObjectNode().put("idLease",lease.toString()).put("epoch",1).put("xp",100).set("quadros",json.createArrayNode());
        mvc.perform(post(ROTA+"/partidas/"+id+"/liquidar").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(liquidar))).andExpect(status().isBadRequest());
        mvc.perform(put(ROTA+"/equipamentos").contentType(MediaType.APPLICATION_JSON).content("{\"slot\":\"arco\",\"item\":\"x\",\"ficha\":\"inventada\"}")).andExpect(status().isBadRequest());
        mvc.perform(get(ROTA+"/partidas/1-1-1-1-1")).andExpect(status().isBadRequest());
        verifyNoInteractions(service,base,equip);
    }
    @Test void consultaOperacaoPrivadaSemCriarOuTransferir()throws Exception{
        UUID op=UUID.randomUUID(),id=UUID.randomUUID(),outra=UUID.randomUUID();
        var t=new WilddrawEconomiaProgressaoServico.TicketV2(id,"campanha-loot-v2",99,102,"ABERTA",1,1,"jardim",false,Map.of("arco","arco-freixo"),473);
        when(service.consultarOperacao(op)).thenReturn(t);
        mvc.perform(get(ROTA+"/operacoes/"+op)).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.body.idPartida").value(id.toString())).andExpect(jsonPath("$.body.idLease").doesNotExist());
        mvc.perform(get(ROTA+"/operacoes/"+outra)).andExpect(status().isOk()).andExpect(jsonPath("$.body").doesNotExist());
        mvc.perform(get(ROTA+"/operacoes/falso")).andExpect(status().isBadRequest());
        when(service.consultarOperacao(op)).thenThrow(new NaoAutenticadoException("Sessão ausente"));
        mvc.perform(get(ROTA+"/operacoes/"+op)).andExpect(status().isUnauthorized());
        verify(service,times(2)).consultarOperacao(op);verify(service).consultarOperacao(outra);
        verifyNoMoreInteractions(service);verifyNoInteractions(base,equip);
    }
    @Test void perfilPrivadoEmissaoEGuardVersaoAntesDeMutar()throws Exception{
        UUID id=UUID.randomUUID(),lease=UUID.randomUUID(),op=UUID.randomUUID();
        var t=new WilddrawEconomiaProgressaoServico.TicketV2(id,"campanha-loot-v2",99,102,"ABERTA",1,1,"jardim",false,Map.of("arco","arco-freixo"),473);
        when(service.emitir(op,lease,1,1)).thenReturn(t);
        when(service.perfil()).thenReturn(new WilddrawEconomiaProgressaoServico.PerfilV2(true,99L,1,0,0,0,0,List.of(),List.of(),Map.of()));
        var n=json.createObjectNode().put("idOperacao",op.toString()).put("idLease",lease.toString()).put("epoch",1).put("capitulo",1);
        mvc.perform(post(ROTA+"/partidas").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(n))).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.body.versao").value("campanha-loot-v2")).andExpect(jsonPath("$.body.idLease").doesNotExist());
        mvc.perform(get(ROTA+"/perfil")).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.body.xpJornada").value(0));
        when(service.consultar(id)).thenThrow(new ConflitoException("WILDDRAW_ECONOMIA_CONFLITO","Versão incompatível."));
        var cmd=json.createObjectNode().put("idLease",lease.toString()).put("epoch",2).put("confirmar",true);
        mvc.perform(post(ROTA+"/partidas/"+id+"/transferir").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(cmd))).andExpect(status().isConflict());
        verifyNoInteractions(base);
        when(service.perfil()).thenThrow(new NaoAutenticadoException("Sessão ausente"));
        mvc.perform(get(ROTA+"/perfil")).andExpect(status().isUnauthorized());
    }
}
