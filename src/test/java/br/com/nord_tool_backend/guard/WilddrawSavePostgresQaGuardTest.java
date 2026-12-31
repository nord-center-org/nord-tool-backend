package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.controller.write.WilddrawSaveController;
import br.com.nord_tool_backend.controller.read.WilddrawSaveReadController;
import br.com.nord_tool_backend.handler.GlobalExceptionHandler;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Opt-in disposable QA cluster only; never connects to application datasource. */
@EnabledIfEnvironmentVariable(named="WILDDRAW_ISOLATED_QA",matches="true")
/** Guarda opt-in de fronteira transacional: autoridade, isolamento ou idempotência em PostgreSQL descartável. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawSavePostgresQaGuardTest {
    @Test void concorrenciaRealDeLeaseSaveETransferencia()throws Exception {
        boolean release="true".equals(System.getenv("WILDDRAW_RELEASE_QA"));
        String banco=release?"wd_release_save":"wilddraw_qa";
        var ds=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:"+(release?"55479/"+banco+"?currentSchema=nord_tool":"55476/"+banco),"qa_wilddraw","");
        var jdbc=new JdbcTemplate(ds);
        String dir=jdbc.queryForObject("SHOW data_directory",String.class).replace('\\','/');
        assertTrue(dir.endsWith(release?"/nord-work/wilddraw-release-db-20261230/cluster":"/nord-work/wd-save-q106-db-20261228/cluster"),"not a disposable Wilddraw QA cluster");
        assertEquals(banco,jdbc.queryForObject("SELECT current_database()",String.class));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_save",Long.class));
        var dados=new WilddrawSaveDados(new NamedParameterJdbcTemplate(ds));
        var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
        var json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
        var clock=Clock.fixed(Instant.parse("2026-12-28T12:00:00Z"),ZoneOffset.UTC);
        var servico=servico(7,dados,tx,json,clock);
        var other=servico(8,dados,tx,json,clock);
        JsonNode snapshot=json.readTree("{\"preferencias\":{\"biotipo\":\"equilibrado\",\"camera\":{\"zoom\":1,\"cinematica\":true},\"som\":{\"efeitosAtivos\":false,\"volumeEfeitos\":65,\"musicaAtiva\":false,\"volumeMusica\":50,\"vibracao\":100},\"avisos\":{\"progresso\":false,\"conquistas\":false,\"contratos\":false}},\"campanhaLocal\":{\"raiz\":99,\"capitulo\":1,\"bioma\":\"jardim\",\"historico\":[{\"raiz\":99,\"capitulo\":1,\"bioma\":\"jardim\"}]},\"descobertas\":{\"biomas\":[\"jardim\"],\"mobs\":[],\"poderes\":[]},\"diario\":{\"origem\":\"vigia\",\"arcosLidos\":[],\"pistas\":[],\"decisoes\":{}},\"checkpointLocal\":null}");
        ExecutorService pool=Executors.newFixedThreadPool(2);
        try{
            var grants=par(pool,()->servico.assumir(UUID.randomUUID(),0,false),()->servico.assumir(UUID.randomUUID(),0,false));
            assertEquals(Set.of("ativa","ocupada"),Set.of(grants.get(0).getSituacao(),grants.get(1).getSituacao()));
            var grant=grants.stream().filter(g->g.getSituacao().equals("ativa")).findFirst().orElseThrow();
            assertNull(grants.stream().filter(g->g.getSituacao().equals("ocupada")).findFirst().orElseThrow().getIdLease());
            UUID id=UUID.randomUUID();
            var retries=par(pool,()->servico.salvar(id,0,1,grant.getIdLease(),grant.getEpoch(),snapshot),
                    ()->servico.salvar(id,0,1,grant.getIdLease(),grant.getEpoch(),snapshot));
            assertTrue(retries.stream().allMatch(r->r.getSituacao().equals("salvo")&&r.getRevisaoAplicada()==1));
            assertEquals(1,retries.stream().filter(WilddrawSaveServico.Resultado::isIdempotente).count());
            assertEquals(1L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_save_operacao",Long.class));
            var next=par(pool,()->servico.salvar(UUID.randomUUID(),1,1,grant.getIdLease(),grant.getEpoch(),snapshot),
                    ()->servico.salvar(UUID.randomUUID(),1,1,grant.getIdLease(),grant.getEpoch(),snapshot));
            assertEquals(Set.of("salvo","conflito_revisao"),Set.of(next.get(0).getSituacao(),next.get(1).getSituacao()));
            assertEquals(2,servico.ler().getRevisao());
            assertEquals(0,other.ler().getRevisao());assertNull(other.ler().getSnapshot());
            var novo=servico.assumir(UUID.randomUUID(),2,true);
            assertEquals("ativa",novo.getSituacao());assertEquals(2,novo.getEpoch());
            assertEquals("lease_perdido",servico.salvar(UUID.randomUUID(),2,1,grant.getIdLease(),grant.getEpoch(),snapshot).getSituacao());
            assertEquals("lease_perdido",other.salvar(UUID.randomUUID(),0,1,novo.getIdLease(),novo.getEpoch(),snapshot).getSituacao());
            assertEquals("salvo",servico.salvar(UUID.randomUUID(),2,1,novo.getIdLease(),novo.getEpoch(),snapshot).getSituacao());
            assertEquals(3,servico.ler().getRevisao());
            assertEquals(2L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_save",Long.class));
            assertEquals(3L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_save_operacao",Long.class));
            assertEquals(2L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_save_lease_operacao",Long.class));
            // HTTP adapter + real persistence (only authentication synthetic).
            final String rota="/api/v1/nord-tool/games/wilddraw-save";
            var mvc=standaloneSetup(new WilddrawSaveController(servico,json), new WilddrawSaveReadController(servico))
                    .setControllerAdvice(new GlobalExceptionHandler(org.mockito.Mockito.mock(br.com.nord_tool_backend.service.ErroMonitoradoService.class)))
                    .setMessageConverters(new JacksonJsonHttpMessageConverter((tools.jackson.databind.json.JsonMapper) json)).build();
            mvc.perform(get(rota)).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"))
                    .andExpect(jsonPath("$.body.revisao").value(3)).andExpect(jsonPath("$.body.atualizado").isString())
                    .andExpect(jsonPath("$.body.idLease").doesNotExist());
            var assumir=json.createObjectNode().put("idOperacao",UUID.randomUUID().toString())
                    .put("revisaoBase",3).put("transferir",false);
            mvc.perform(post(rota+"/lease/assumir").contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsBytes(assumir))).andExpect(status().isConflict())
                    .andExpect(header().string("Cache-Control","no-store"))
                    .andExpect(jsonPath("$.body.situacao").value("ocupada"))
                    .andExpect(jsonPath("$.body.idLease").doesNotExist());
            assumir.put("idOperacao",UUID.randomUUID().toString()).put("transferir",true);
            var resp=mvc.perform(post(rota+"/lease/assumir").contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsBytes(assumir))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.body.epoch").value(3)).andExpect(jsonPath("$.body.expiraEm").isString()).andReturn();
            var corpo=json.readTree(resp.getResponse().getContentAsByteArray()).path("body");
            var gravar=json.createObjectNode().put("idOperacao",UUID.randomUUID().toString()).put("revisaoBase",3)
                    .put("schema",1).put("idLease",corpo.get("idLease").textValue()).put("epoch",3);
            gravar.set("snapshot",snapshot);
            mvc.perform(put(rota).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(gravar)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.body.revisaoAplicada").value(4));
            mvc.perform(put(rota).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(gravar)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.body.idempotente").value(true));
            gravar.put("usuario",8);
            mvc.perform(put(rota).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(gravar)))
                    .andExpect(status().isBadRequest());
            gravar.remove("usuario");
            gravar.put("idOperacao",UUID.randomUUID().toString()).put("revisaoBase",4);
            ((tools.jackson.databind.node.ObjectNode)gravar.get("snapshot")).put("moedas",99999);
            mvc.perform(put(rota).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(gravar)))
                    .andExpect(status().isBadRequest());
            assertEquals(4,servico.ler().getRevisao());assertEquals(0,other.ler().getRevisao());
            assertEquals(4L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_save_operacao",Long.class));
            var liberar=json.createObjectNode().put("idLease",corpo.get("idLease").textValue()).put("epoch",3);
            mvc.perform(post(rota+"/lease/liberar").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(liberar)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.body.situacao").value("liberada"))
                    .andExpect(jsonPath("$.body.atual.ocupada").value(false));
            mvc.perform(post(rota+"/lease/liberar").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(liberar)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.body.situacao").value("liberada"));
            var nova=servico.assumir(UUID.randomUUID(),4,false);assertEquals("ativa",nova.getSituacao());assertEquals(4,nova.getEpoch());
            mvc.perform(post(rota+"/lease/liberar").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(liberar)))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.body.situacao").value("lease_perdido"));
            assertTrue(servico.ler().isOcupada());assertEquals(4,servico.ler().getRevisao());

            var v2=servico(9,dados,tx,json,clock);
            JsonNode fixture;
            try(var in=getClass().getResourceAsStream("/wilddraw-save-native-v2.json")){assertNotNull(in);fixture=json.readTree(in);}
            var leaseV2=v2.assumir(UUID.randomUUID(),0,false);
            assertEquals("salvo",v2.salvar(UUID.randomUUID(),0,2,leaseV2.getIdLease(),leaseV2.getEpoch(),fixture).getSituacao());
            assertEquals(2,v2.ler().getSchema());assertEquals(1,v2.ler().getRevisao());
            assertEquals(fixture.path("checkpointLocal").path("dados").path("estado").path("corpo"),v2.ler().getSnapshot().path("checkpointLocal").path("dados").path("estado").path("corpo"));
            assertEquals(4,servico.ler().getRevisao());assertEquals(0,other.ler().getRevisao());


        }finally{pool.shutdownNow();}
    }
    private static WilddrawSaveServico servico(long id,WilddrawSaveDados dados,TransactionTemplate tx,ObjectMapper json,Clock relogio){
        var auth=mock(AutorizacaoService.class);
        var u=new UsuarioAutenticado(id,null,null,null,0,relogio.instant());
        when(auth.exigir(Modulo.GAMES,Acao.LEITURA)).thenReturn(u);
        when(auth.exigir(Modulo.GAMES,Acao.ESCRITA)).thenReturn(u);
        return new WilddrawSaveServico(auth,dados,tx,json,relogio);
    }
    private static <T> List<T> par(ExecutorService pool,Callable<T> a,Callable<T> b)throws Exception{
        CountDownLatch ready=new CountDownLatch(2),go=new CountDownLatch(1);
        Future<T> x=pool.submit(()->{ready.countDown();go.await();return a.call();});
        Future<T> y=pool.submit(()->{ready.countDown();go.await();return b.call();});
        assertTrue(ready.await(5,TimeUnit.SECONDS));go.countDown();
        return List.of(x.get(20,TimeUnit.SECONDS),y.get(20,TimeUnit.SECONDS));
    }
}
