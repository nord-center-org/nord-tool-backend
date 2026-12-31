package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.controller.write.WilddrawSaveController;
import br.com.nord_tool_backend.controller.read.WilddrawSaveReadController;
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
class WilddrawSaveControllerGuardTest {
    private static final String ROTA="/api/v1/nord-tool/games/wilddraw-save";
    private final ObjectMapper json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
    private final WilddrawSaveServico service=mock(WilddrawSaveServico.class);
    private final org.springframework.test.web.servlet.MockMvc mvc=standaloneSetup(new WilddrawSaveController(service,json), new WilddrawSaveReadController(service))
            .setControllerAdvice(new GlobalExceptionHandler(org.mockito.Mockito.mock(br.com.nord_tool_backend.service.ErroMonitoradoService.class))).build();

    @Test void rotaNaoAtivaPorPadrao(){
        new ApplicationContextRunner().withUserConfiguration(WilddrawSaveController.class,WilddrawSaveServico.class)
                .run(ctx->{assertFalse(ctx.containsBean("wilddrawSaveController"));
                    assertTrue(ctx.getBeansOfType(WilddrawSaveController.class).isEmpty());
                    assertTrue(ctx.getBeansOfType(WilddrawSaveServico.class).isEmpty());});
    }

    @Test void rejeitaCamposExtrasDuplicadosTrailingProfundidadeETamanho()throws Exception{
        String id=UUID.randomUUID().toString(),base="{\"idOperacao\":\""+id+"\",\"revisaoBase\":0,\"transferir\":false}";
        for(String corpo:new String[]{base+"{}",base.replace("\"transferir\":false","\"transferir\":false,\"transferir\":true"),
                base.replace("0,","0.5,"),base.replace("false","null"),base.replace("false","\"false\""),
                base.replace("\"revisaoBase\":0","\"revisaoBase\":0,\"usuario\":8"),"{}".repeat(3000),
                "{\"idOperacao\":"+"[".repeat(40)+"0"+"]".repeat(40)+",\"revisaoBase\":0,\"transferir\":false}"}){
            mvc.perform(post(ROTA+"/lease/assumir").contentType(MediaType.APPLICATION_JSON).content(corpo))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.cdErro").value("WILDDRAW_SAVE_INVALIDO"));
        }
        verifyNoInteractions(service);
    }

    @Test void logsNaoIncluemTokenOuSnapshot(){
        UUID token=UUID.randomUUID();
        var snapshot=json.createObjectNode().put("marcadorPrivado","save-privado");
        var visao=new WilddrawSaveServico.Visao(1,1,snapshot,java.time.Instant.EPOCH,true);
        var lease=new WilddrawSaveServico.Lease("ativa",token,1L,java.time.Instant.EPOCH,visao);
        assertFalse(lease.toString().contains(token.toString()));
        assertFalse(lease.toString().contains("save-privado"));
        assertFalse(visao.toString().contains("marcadorPrivado"));
    }

    @Test void renovacaoNaoAceitaEpochInvalidoOuUuidAbreviado()throws Exception{
        var uid=UUID.randomUUID();
        for(String corpo:new String[]{"{\"idLease\":\"1-1-1-1-1\",\"epoch\":1}",
                "{\"idLease\":\""+uid+"\",\"epoch\":0}",
                "{\"idLease\":\""+uid+"\",\"epoch\":9007199254740992}"}){
            mvc.perform(post(ROTA+"/lease/renovar").contentType(MediaType.APPLICATION_JSON).content(corpo))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(service);
    }
}
