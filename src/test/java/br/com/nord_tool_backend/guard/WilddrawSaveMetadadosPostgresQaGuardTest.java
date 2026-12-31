package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.controller.write.WilddrawSaveMetadadosController;
import br.com.nord_tool_backend.controller.read.WilddrawSaveMetadadosReadController;
import br.com.nord_tool_backend.handler.GlobalExceptionHandler;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.security.*;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named="WILDDRAW_ISOLATED_QA",matches="true")
/** Guarda opt-in de fronteira transacional: autoridade, isolamento ou idempotência em PostgreSQL descartável. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawSaveMetadadosPostgresQaGuardTest {
    @Test void revisaoPortatilNaoInterrompePartidaEConcorrentesPreservamDados()throws Exception{
        var ds=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:55477/wilddraw_metadados_q106_qa2","qa_wilddraw","");
        var jdbc=new JdbcTemplate(ds);
        assertEquals("wilddraw_metadados_q106_qa2",jdbc.queryForObject("SELECT current_database()",String.class));
        assertTrue(jdbc.queryForObject("SHOW data_directory",String.class).replace('\\','/').endsWith("/nord-work/wd-q108-capacidades-db-20261229/cluster"));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_save",Long.class));
        var named=new NamedParameterJdbcTemplate(ds);var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
        var json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();var auth=auth(7);var otherAuth=auth(8);
        var save=new WilddrawSaveServico(auth,new WilddrawSaveDados(named),tx,json,Clock.systemUTC());
        var meta=new WilddrawSaveMetadadosServico(auth,named,tx,json);var outro=new WilddrawSaveMetadadosServico(otherAuth,named,tx,json);
        ObjectNode completo;try(var in=getClass().getResourceAsStream("/wilddraw-save-native-v2.json")){assertNotNull(in);completo=(ObjectNode)json.readTree(in);}
        var s=completo.deepCopy();s.putNull("checkpointLocal");
        var grant=save.assumir(UUID.randomUUID(),0,false);assertEquals("ativa",grant.getSituacao());
        assertEquals("salvo",save.salvar(UUID.randomUUID(),0,2,grant.getIdLease(),grant.getEpoch(),completo).getSituacao());
        var leaseAntes=jdbc.queryForMap("SELECT nr_epoch,id_lease,dh_lease_expiracao,nr_revisao,js_snapshot FROM wilddraw_save WHERE id_usuario=7");
        assertEquals(0,meta.ler().getRevisao());assertEquals(0,outro.ler().getRevisao());
        UUID op=UUID.randomUUID();var primeira=meta.salvar(op,0,s);assertEquals("salvo",primeira.getSituacao());assertEquals(1,primeira.getAtual().getRevisao());
        assertTrue(meta.salvar(op,0,s).isIdempotente());assertEquals(1,meta.ler().getRevisao());assertNull(outro.ler().getSnapshot());
        assertThrows(EntradaInvalidaException.class,()->meta.salvar(UUID.randomUUID(),1,completo));
        ObjectNode a=s.deepCopy(),b=s.deepCopy();((ObjectNode)a.get("preferencias")).put("biotipo","atletico");((ObjectNode)b.get("preferencias")).put("biotipo","robusto");
        assertEquals("conflito",meta.salvar(op,0,a).getSituacao());
        var pool=Executors.newFixedThreadPool(2);try{
            var ready=new CountDownLatch(2);var go=new CountDownLatch(1);
            var f1=pool.submit(()->{ready.countDown();go.await();return meta.salvar(UUID.randomUUID(),1,a);});
            var f2=pool.submit(()->{ready.countDown();go.await();return meta.salvar(UUID.randomUUID(),1,b);});
            assertTrue(ready.await(10,TimeUnit.SECONDS));go.countDown();
            assertEquals(Set.of("salvo","conflito"),Set.of(f1.get(20,TimeUnit.SECONDS).getSituacao(),f2.get(20,TimeUnit.SECONDS).getSituacao()));
        }finally{pool.shutdownNow();}
        assertEquals(2,meta.ler().getRevisao());assertEquals(0,outro.ler().getRevisao());
        assertEquals(leaseAntes,jdbc.queryForMap("SELECT nr_epoch,id_lease,dh_lease_expiracao,nr_revisao,js_snapshot FROM wilddraw_save WHERE id_usuario=7"));
        final String rota="/api/v1/nord-tool/games/wilddraw-save/metadados";
        var mvc=standaloneSetup(new WilddrawSaveMetadadosController(meta,json), new WilddrawSaveMetadadosReadController(meta,json)).setControllerAdvice(new GlobalExceptionHandler(org.mockito.Mockito.mock(br.com.nord_tool_backend.service.ErroMonitoradoService.class)))
                .setMessageConverters(new JacksonJsonHttpMessageConverter((tools.jackson.databind.json.JsonMapper) json)).build();
        mvc.perform(get(rota)).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"))
                .andExpect(jsonPath("$.body.revisao").value(2)).andExpect(jsonPath("$.body.idLease").doesNotExist());
        var body=json.createObjectNode().put("idOperacao",UUID.randomUUID().toString()).put("revisaoBase",2);body.set("snapshot",s);
        mvc.perform(put(rota).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.body.atual.revisao").value(3));
        body.put("idUsuario",8);mvc.perform(put(rota).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body))).andExpect(status().isBadRequest());
        body.remove("idUsuario");body.put("idOperacao",UUID.randomUUID().toString()).put("revisaoBase",3);s.put("moedas",99999);
        mvc.perform(put(rota).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body))).andExpect(status().isBadRequest());
        assertEquals(3,meta.ler().getRevisao());assertEquals(0,outro.ler().getRevisao());assertEquals(leaseAntes,jdbc.queryForMap("SELECT nr_epoch,id_lease,dh_lease_expiracao,nr_revisao,js_snapshot FROM wilddraw_save WHERE id_usuario=7"));
        assertEquals("salvo",save.salvar(UUID.randomUUID(),1,2,grant.getIdLease(),grant.getEpoch(),completo).getSituacao());
    }
    private static AutorizacaoService auth(long id){var a=mock(AutorizacaoService.class);var u=new UsuarioAutenticado(id,null,null,null,0,Instant.now());when(a.exigir(Modulo.GAMES,Acao.LEITURA)).thenReturn(u);when(a.exigir(Modulo.GAMES,Acao.ESCRITA)).thenReturn(u);return a;}
}