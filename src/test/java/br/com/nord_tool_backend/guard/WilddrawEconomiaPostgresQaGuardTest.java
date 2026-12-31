package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.controller.write.WilddrawEconomiaController;
import br.com.nord_tool_backend.controller.read.WilddrawEconomiaReadController;
import br.com.nord_tool_backend.handler.GlobalExceptionHandler;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.security.*;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="WILDDRAW_ECONOMIA_QA",matches="true")
/** Guarda opt-in de fronteira transacional: autoridade, isolamento ou idempotência em PostgreSQL descartável. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawEconomiaPostgresQaGuardTest {
    private final ObjectMapper json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
    @Test void receitaOriginadaNoMotorLiquidaUmaVezMesmoComConcorrenciaEOffline()throws Exception{
        boolean release="true".equals(System.getenv("WILDDRAW_RELEASE_QA"));
        String banco=release?"wd_release_economia":"wilddraw_qa";
        var ds=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:"+(release?"55479/"+banco+"?currentSchema=nord_tool":"55476/"+banco),"qa_wilddraw","");
        var jdbc=new JdbcTemplate(ds);String dir=jdbc.queryForObject("SHOW data_directory",String.class).replace('\\','/');
        assertTrue(dir.endsWith(release?"/nord-work/wilddraw-release-db-20261230/cluster":"/nord-work/wd-save-q106-db-20261228/cluster"));
        assertEquals(banco,jdbc.queryForObject("SELECT current_database()",String.class));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_partida",Long.class));
        var saves=new WilddrawSaveDados(new NamedParameterJdbcTemplate(ds));var dados=new WilddrawEconomiaDados(new NamedParameterJdbcTemplate(ds));
        var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
        var replay=new WilddrawReplayEconomiaClient(json,"node","scripts/wilddraw-campanha-economia-replay.cjs");
        var clock=new Relogio();
        var a=auth(7,clock);var servico7=new WilddrawEconomiaServico(a,saves,dados,replay,tx,json,clock);
        var save7=new WilddrawSaveServico(a,saves,tx,json,clock);var l7=save7.assumir(UUID.randomUUID(),0,false);
        UUID op=UUID.randomUUID();var t7=servico7.emitir(op,l7.getIdLease(),l7.getEpoch());
        assertEquals(t7,servico7.emitir(op,l7.getIdLease(),l7.getEpoch()));assertEquals("ABERTA",t7.getEstado());
        assertThrows(ConflitoException.class,()->servico7.emitir(UUID.randomUUID(),l7.getIdLease(),l7.getEpoch()));
        var b=auth(8,clock);var servico8=new WilddrawEconomiaServico(b,saves,dados,replay,tx,json,clock);
        JsonNode quadros;try(var in=getClass().getResourceAsStream("/wilddraw-economia-replay-inicial.json")){assertNotNull(in);quadros=json.readTree(in).get("quadros");}
        assertThrows(EntradaInvalidaException.class,()->servico8.liquidar(t7.getIdPartida(),l7.getIdLease(),l7.getEpoch(),quadros));
        assertEquals(t7,servico7.aberta());assertEquals(t7,servico7.consultar(t7.getIdPartida()));
        var prefixo=json.readTree("[[10,0,0,0,null,false]]");var estendido=json.readTree("[[15,0,0,0,null,false],[1,2,0,0,null,false]]");
        var opPrefixo=UUID.randomUUID();var id7=t7.getIdPartida();
        assertEquals(0,servico7.prefixo(id7).getRevisao());
        var salvo=servico7.guardarPrefixo(id7,l7.getIdLease(),l7.getEpoch(),opPrefixo,0,false,prefixo);
        assertEquals(1,salvo.getRevisao());assertEquals(10,salvo.getTicks());assertEquals(salvo,servico7.prefixo(id7));
        assertEquals(salvo,servico7.guardarPrefixo(id7,l7.getIdLease(),l7.getEpoch(),opPrefixo,0,false,prefixo));
        assertThrows(ConflitoException.class,()->servico7.guardarPrefixo(id7,l7.getIdLease(),l7.getEpoch(),opPrefixo,0,false,estendido));
        assertThrows(ConflitoException.class,()->servico7.guardarPrefixo(id7,l7.getIdLease(),l7.getEpoch(),UUID.randomUUID(),0,false,estendido));
        assertThrows(EntradaInvalidaException.class,()->servico8.prefixo(id7));
        assertEquals(0,servico7.carteira().getRevisao());
        var l7nova=save7.assumir(UUID.randomUUID(),0,true);
        assertThrows(ConflitoException.class,()->servico7.liquidar(t7.getIdPartida(),l7.getIdLease(),l7.getEpoch(),quadros));
        var transferido=servico7.transferir(t7.getIdPartida(),l7nova.getIdLease(),l7nova.getEpoch());
        assertEquals(t7.getIdPartida(),transferido.getIdPartida());assertEquals(t7.getRaiz(),transferido.getRaiz());
        assertEquals(t7.getSementeCombate(),transferido.getSementeCombate());assertEquals(l7nova.getEpoch(),transferido.getEpoch());
        assertEquals(transferido,servico7.transferir(t7.getIdPartida(),l7nova.getIdLease(),l7nova.getEpoch()));
        assertEquals(salvo,servico7.prefixo(id7));
        assertThrows(ConflitoException.class,()->servico7.guardarPrefixo(id7,l7.getIdLease(),l7.getEpoch(),UUID.randomUUID(),1,false,estendido));
        assertThrows(ConflitoException.class,()->servico7.guardarPrefixo(id7,l7nova.getIdLease(),l7nova.getEpoch(),UUID.randomUUID(),1,false,json.readTree("[[10,1,0,0,null,false]]")));
        var fim=servico7.guardarPrefixo(id7,l7nova.getIdLease(),l7nova.getEpoch(),UUID.randomUUID(),1,true,estendido);
        assertEquals(2,fim.getRevisao());assertEquals(16,fim.getTicks());assertTrue(fim.isTerminalDeclarado());
        assertThrows(ConflitoException.class,()->servico7.guardarPrefixo(id7,l7nova.getIdLease(),l7nova.getEpoch(),UUID.randomUUID(),2,false,estendido));
        assertThrows(ConflitoException.class,()->servico7.liquidar(t7.getIdPartida(),l7.getIdLease(),l7.getEpoch(),quadros));
        assertThrows(ConflitoException.class,()->servico7.cancelar(t7.getIdPartida(),l7.getIdLease(),l7.getEpoch()));
        var cancelado=servico7.cancelar(t7.getIdPartida(),l7nova.getIdLease(),l7nova.getEpoch());
        assertEquals("CANCELADA",cancelado.getEstado());assertEquals(cancelado,servico7.cancelar(t7.getIdPartida(),l7nova.getIdLease(),l7nova.getEpoch()));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_prefixo WHERE id_usuario=7",Long.class));
        assertNull(servico7.aberta());assertNotEquals(t7.getIdPartida(),servico7.emitir(UUID.randomUUID(),l7nova.getIdLease(),l7nova.getEpoch()).getIdPartida());
        assertEquals(0,servico7.carteira().getMoedas());assertEquals(0,servico8.carteira().getMoedas());

        // Ticket de fixture puramente sintética com as sementes da partida real gravada no motor.
        var c=auth(9,clock);var save9=new WilddrawSaveServico(c,saves,tx,json,clock);
        var l9=save9.assumir(UUID.randomUUID(),0,false);
        var servico9=new WilddrawEconomiaServico(c,saves,dados,replay,tx,json,clock);
        UUID id=UUID.fromString("12345678-90ab-cdef-1234-567890abcdef");
        tx.execute(st->{saves.bloquear(9);dados.inserir(new WilddrawEconomiaDados.Partida(id,9,UUID.randomUUID(),l9.getEpoch(),l9.getIdLease(),
                WilddrawReplayEconomiaClient.VERSAO,99,102,"ABERTA",null),clock.instant());return null;});
        var primeiraParte=json.createArrayNode();primeiraParte.add(quadros.get(0));
        var p9=servico9.guardarPrefixo(id,l9.getIdLease(),l9.getEpoch(),UUID.randomUUID(),0,false,primeiraParte);
        assertEquals(1,p9.getRevisao());assertEquals(0,servico9.carteira().getRevisao());
        assertThrows(ConflitoException.class,()->servico9.liquidar(id,l9.getIdLease(),l9.getEpoch(),json.readTree("[[1,127,0,0,null,false]]")));
        var mvcAntes=standaloneSetup(new WilddrawEconomiaController(servico9,json), new WilddrawEconomiaReadController(servico9)).setControllerAdvice(new GlobalExceptionHandler(org.mockito.Mockito.mock(br.com.nord_tool_backend.service.ErroMonitoradoService.class)))
                .setMessageConverters(new JacksonJsonHttpMessageConverter((tools.jackson.databind.json.JsonMapper) json)).build();
        mvcAntes.perform(get("/api/v1/nord-tool/games/wilddraw-economia/partidas/"+id+"/prefixo")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.body.revisao").value(1)).andExpect(jsonPath("$.body.partida").value(id.toString()));
        var corpoPrefixo=json.createObjectNode().put("idLease",l9.getIdLease().toString()).put("epoch",l9.getEpoch()).put("idOperacao",UUID.randomUUID().toString()).put("revisaoBase",1).put("terminalDeclarado",true);
        corpoPrefixo.set("quadros",quadros);
        mvcAntes.perform(put("/api/v1/nord-tool/games/wilddraw-economia/partidas/"+id+"/prefixo").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(corpoPrefixo)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.body.revisao").value(2)).andExpect(jsonPath("$.body.ticks").value(27525));
        assertEquals(0,servico9.carteira().getRevisao());
        clock.t=clock.t.plusSeconds(100);assertFalse(save9.ler().isOcupada()); // offline: mesmo epoch, lease expirado
        var pool=Executors.newFixedThreadPool(2);var inicio=new CountDownLatch(1);
        try{
            Callable<WilddrawEconomiaServico.Liquidacao> f=()->{inicio.await();return servico9.liquidar(id,l9.getIdLease(),l9.getEpoch(),quadros);};
            var x=pool.submit(f);var y=pool.submit(f);inicio.countDown();
            var r=x.get(90,TimeUnit.SECONDS);var s=y.get(90,TimeUnit.SECONDS);
            assertNotEquals(r.isIdempotente(),s.isIdempotente());assertEquals(r.getRecibo(),s.getRecibo());
            assertEquals(742,r.getRecibo().getMoedas());assertEquals(4,r.getRecibo().getDiamantes());assertEquals(27525,r.getRecibo().getTicks());
            assertEquals(1,servico9.carteira().getRevisao());assertEquals(742,servico9.carteira().getMoedas());assertEquals(4,servico9.carteira().getDiamantes());
        }finally{pool.shutdownNow();}
        assertTrue(servico9.liquidar(id,l9.getIdLease(),l9.getEpoch(),quadros).isIdempotente());
        assertThrows(ConflitoException.class,()->servico9.liquidar(id,l9.getIdLease(),l9.getEpoch(),json.readTree("[[1,0,0,0,null,false]]")));
        assertEquals(742,servico9.consultarRecibo(id).getRecibo().getMoedas());
        assertThrows(EntradaInvalidaException.class,()->servico8.consultarRecibo(id));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_prefixo",Long.class));
        assertEquals(1L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_recibo",Long.class));
        assertEquals(0,servico8.carteira().getRevisao());
        var mvc=standaloneSetup(new WilddrawEconomiaController(servico9,json), new WilddrawEconomiaReadController(servico9))
                .setControllerAdvice(new GlobalExceptionHandler(org.mockito.Mockito.mock(br.com.nord_tool_backend.service.ErroMonitoradoService.class)))
                .setMessageConverters(new JacksonJsonHttpMessageConverter((tools.jackson.databind.json.JsonMapper) json)).build();
        String rota="/api/v1/nord-tool/games/wilddraw-economia",partida=rota+"/partidas/"+id;
        mvc.perform(get(rota+"/carteira")).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"))
                .andExpect(jsonPath("$.body.revisao").value(1)).andExpect(jsonPath("$.body.moedas").value(742));
        mvc.perform(get(partida)).andExpect(status().isOk()).andExpect(jsonPath("$.body.estado").value("LIQUIDADA"))
                .andExpect(jsonPath("$.body.idLease").doesNotExist());
        mvc.perform(get(partida+"/recibo")).andExpect(status().isOk()).andExpect(jsonPath("$.body.recibo.diamantes").value(4));
        var body=json.createObjectNode().put("idLease",l9.getIdLease().toString()).put("epoch",l9.getEpoch());body.set("quadros",quadros);
        mvc.perform(post(partida+"/liquidar").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.body.idempotente").value(true));
        body.put("moedas",999999);
        mvc.perform(post(partida+"/liquidar").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body)))
                .andExpect(status().isBadRequest());
        assertEquals(742,servico9.carteira().getMoedas());

    }
    private static AutorizacaoService auth(long conta,Clock c){
        var a=mock(AutorizacaoService.class);var u=new UsuarioAutenticado(conta,null,null,null,0,c.instant());
        when(a.exigir(Modulo.GAMES,Acao.LEITURA)).thenReturn(u);when(a.exigir(Modulo.GAMES,Acao.ESCRITA)).thenReturn(u);return a;
    }
    private static final class Relogio extends Clock{
        Instant t=Instant.parse("2026-12-28T12:00:00Z");
        public ZoneId getZone(){return ZoneOffset.UTC;}public Clock withZone(ZoneId z){return this;}public Instant instant(){return t;}
    }
}
