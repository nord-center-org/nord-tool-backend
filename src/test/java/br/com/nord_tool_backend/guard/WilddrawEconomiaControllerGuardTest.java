package br.com.nord_tool_backend.service.impl;
import br.com.nord_tool_backend.controller.write.WilddrawEconomiaController;
import br.com.nord_tool_backend.controller.read.WilddrawEconomiaReadController;
import br.com.nord_tool_backend.handler.GlobalExceptionHandler;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.MediaType;
import java.util.UUID;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

/** Guarda de contrato HTTP, autorização e limites da fronteira do servidor. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawEconomiaControllerGuardTest {
    private static final String ROTA="/api/v1/nord-tool/games/wilddraw-economia";
    private final ObjectMapper json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
    private final WilddrawEconomiaServico service=mock(WilddrawEconomiaServico.class);
    private final org.springframework.test.web.servlet.MockMvc mvc=standaloneSetup(new WilddrawEconomiaController(service,json), new WilddrawEconomiaReadController(service))
            .setControllerAdvice(new GlobalExceptionHandler(org.mockito.Mockito.mock(br.com.nord_tool_backend.service.ErroMonitoradoService.class))).build();
    @Test void apiExigeAsDuasFlags(){
        new ApplicationContextRunner().withUserConfiguration(WilddrawEconomiaController.class,WilddrawEconomiaServico.class)
                .withPropertyValues("wilddraw.economia.habilitada=true")
                .run(ctx->{assertTrue(ctx.getBeansOfType(WilddrawEconomiaController.class).isEmpty());assertTrue(ctx.getBeansOfType(WilddrawEconomiaServico.class).isEmpty());});
        new ApplicationContextRunner().withUserConfiguration(WilddrawEconomiaController.class,WilddrawEconomiaServico.class)
                .withPropertyValues("wilddraw.save.habilitado=true")
                .run(ctx->{assertTrue(ctx.getBeansOfType(WilddrawEconomiaController.class).isEmpty());assertTrue(ctx.getBeansOfType(WilddrawEconomiaServico.class).isEmpty());});
    }
    @Test void consultasEconomicasDelimitamLeiturasESnapshots() throws Exception {
        var tipo=WilddrawEconomiaServico.class;
        for(var nome:new String[]{"carteira","aberta","consultar","prefixo","consultarRecibo"}){
            var metodo=nome.equals("carteira")||nome.equals("aberta")?tipo.getMethod(nome):tipo.getMethod(nome,UUID.class);
            var tx=metodo.getAnnotation(org.springframework.transaction.annotation.Transactional.class);
            assertNotNull(tx,nome);assertTrue(tx.readOnly(),nome);
            if(nome.equals("prefixo")||nome.equals("consultarRecibo")){
                assertEquals(org.springframework.transaction.annotation.Isolation.REPEATABLE_READ,tx.isolation(),nome);
                assertEquals(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW,tx.propagation(),nome);
            }
        }
    }

    @Test void rejeitaAlteracaoEconomicaOuAcaoNaoConfirmada()throws Exception{
        String id=UUID.randomUUID().toString(),lease=UUID.randomUUID().toString();
        String base="{\"idLease\":\""+lease+"\",\"epoch\":1";
        String partida=ROTA+"/partidas/"+id;
        for(String acao:new String[]{"transferir","cancelar"}){
            for(String b:new String[]{base+"}",base+",\"confirmar\":false}",base+",\"confirmar\":\"true\"}",base+",\"confirmar\":true,\"confirmar\":false}"})
                mvc.perform(post(partida+"/"+acao).contentType(MediaType.APPLICATION_JSON).content(b)).andExpect(status().isBadRequest());
        }
        for(String b:new String[]{base+",\"quadros\":[],\"moedas\":999}",base+",\"quadros\":[],\"usuario\":9}",base+",\"quadros\":[],\"score\":12}",base+",\"quadros\":[],\"seed\":7}",base+",\"quadros\":[]}{}"})
            mvc.perform(post(partida+"/liquidar").contentType(MediaType.APPLICATION_JSON).content(b)).andExpect(status().isBadRequest());
        mvc.perform(get(ROTA+"/partidas/1-1-1-1-1")).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
    @Test void encaminhaSomenteConfirmacaoExplicitaECarteiraSemCache()throws Exception{
        UUID id=UUID.randomUUID(),lease=UUID.randomUUID();var ticket=new WilddrawEconomiaServico.Ticket(id,"campanha-inicial-v1",1,2,"ABERTA",2);
        when(service.transferir(id,lease,2)).thenReturn(ticket);
        when(service.carteira()).thenReturn(new WilddrawEconomiaServico.Carteira(0,0,0));
        mvc.perform(post(ROTA+"/partidas/"+id+"/transferir").contentType(MediaType.APPLICATION_JSON)
                .content("{\"idLease\":\""+lease+"\",\"epoch\":2,\"confirmar\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.body.epoch").value(2)).andExpect(jsonPath("$.body.idLease").doesNotExist());
        mvc.perform(get(ROTA+"/carteira")).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.body.moedas").value(0));
        verify(service).transferir(id,lease,2);
    }
}
