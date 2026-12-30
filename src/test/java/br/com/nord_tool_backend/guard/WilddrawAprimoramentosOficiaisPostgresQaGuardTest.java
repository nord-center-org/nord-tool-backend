package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.*;
import br.com.nord_tool_backend.security.*;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Guarda opt-in de fronteira transacional: autoridade, isolamento ou idempotência em PostgreSQL descartável. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawAprimoramentosOficiaisPostgresQaGuardTest {
    @Test void sorteioReplicaFnvOriginal(){
        UUID id=UUID.fromString("12345678-90ab-cdef-1234-567890ab0002");
        for(int e:List.of(2097,2298,2778,2889))assertNull(WilddrawAprimoramentosOficiaisDados.gemaDoSaque(new WilddrawAprimoramentosOficiaisDados.Saque(id,"loot",1,e,"jardim","elite")));
        assertEquals("esmeralda",WilddrawAprimoramentosOficiaisDados.gemaDoSaque(new WilddrawAprimoramentosOficiaisDados.Saque(id,"loot",1,3289,"jardim","chefe")));
    }
    @Test @EnabledIfEnvironmentVariable(named="WILDDRAW_APRIMORAMENTO_QA",matches="true")
    void lootRealAutorizaGemaEncantoERecuperacao()throws Exception{
        var ds=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:55476/wilddraw_aprimoramento_qa","qa_wilddraw","");var jdbc=new JdbcTemplate(ds);
        assertEquals("wilddraw_aprimoramento_qa",jdbc.queryForObject("SELECT current_database()",String.class));
        assertTrue(jdbc.queryForObject("SHOW data_directory",String.class).replace('\\','/').endsWith("/nord-work/wd-save-q106-db-20261228/cluster"));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_campanha",Long.class));
        var named=new NamedParameterJdbcTemplate(ds);var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));var json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
        var saves=new WilddrawSaveDados(named);var dados=new WilddrawEconomiaDados(named);var progresso=new WilddrawEconomiaProgressaoDados(named,json);
        var cat=new WilddrawCatalogoEconomiaV3(json,"scripts/wilddraw-catalogo-economia-v3.json");var reforco=new WilddrawReforcoOficialDados(named);
        var clock=Clock.fixed(Instant.parse("2026-12-28T15:00:00Z"),ZoneOffset.UTC);var a=auth(7,clock);var aprimora=new WilddrawAprimoramentosOficiaisDados(named);
        var s=new WilddrawAprimoramentosOficiaisServico(a,saves,dados,progresso,reforco,aprimora,cat,tx,clock,true);
        var outro=new WilddrawAprimoramentosOficiaisServico(auth(8,clock),saves,dados,progresso,reforco,aprimora,cat,tx,clock,true);
        var suspenso=new WilddrawAprimoramentosOficiaisServico(a,saves,dados,progresso,reforco,aprimora,cat,tx,clock,false);
        var lease=new WilddrawSaveServico(a,saves,tx,json,clock).assumir(UUID.randomUUID(),0,false);
        var replay=new WilddrawReplayEconomiaV2Client(json,"node","scripts/wilddraw-campanha-economia-v2-replay.cjs");
        var base=new WilddrawEconomiaServico(a,saves,dados,new WilddrawReplayEconomiaClient(json,"node","scripts/wilddraw-campanha-economia-replay.cjs"),tx,json,clock);
        var v2=new WilddrawEconomiaProgressaoServico(a,saves,dados,progresso,replay,tx,json,clock);
        String v=WilddrawAprimoramentosOficiaisServico.VERSAO,item="inicio:gibao-couro";UUID id=UUID.fromString("12345678-90ab-cdef-1234-567890ab0002");
        tx.execute(st->{saves.bloquear(7);progresso.iniciar(7,99,clock.instant());
            dados.inserir(new WilddrawEconomiaDados.Partida(id,7,UUID.randomUUID(),lease.getEpoch(),lease.getIdLease(),WilddrawReplayEconomiaV2Client.VERSAO,99,102,"ABERTA",null),clock.instant());
            progresso.inserirRegra(7,id,new WilddrawEconomiaProgressaoDados.Regra(1,"jardim",false,progresso.carga(7),progresso.vagas(7)));return null;});
        assertEquals(0,s.cotar().getEstoque().get("esmeralda"));
        assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,item,0,"esmeralda","GEMA",2,0));
        tools.jackson.databind.JsonNode q;try(var in=getClass().getResourceAsStream("/wilddraw-economia-v2-replay.json")){assertNotNull(in);q=json.readTree(in).get("quadros");}
        base.guardarPrefixo(id,lease.getIdLease(),lease.getEpoch(),UUID.randomUUID(),0,true,q);
        var pago=v2.liquidar(id,lease.getIdLease(),lease.getEpoch(),q);assertEquals(1,pago.getRevisaoCarteira());
        assertEquals(1,s.cotar().getEstoque().get("esmeralda"));assertEquals(5L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_gema_saque",Long.class));assertEquals(1L,jdbc.queryForObject("SELECT nr_revisao FROM wilddraw_economia_gema_cursor WHERE id_usuario=7",Long.class));
        assertTrue(v2.liquidar(id,lease.getIdLease(),lease.getEpoch(),q).isIdempotente());assertEquals(1,s.cotar().getEstoque().get("esmeralda"));
        var ref=new WilddrawReforcoOficialServico(a,saves,dados,progresso,reforco,cat,tx,clock,true);
        ref.executar(UUID.randomUUID(),"reforco-v1",item,"MOEDAS",0,1);
        assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,item,0,"esmeralda","GEMA",1,2));
        ref.executar(UUID.randomUUID(),"reforco-v1",item,"MOEDAS",1,2);
        var antes=dados.carteira(7);assertEquals(3,antes.getRevisao());
        assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,item,-1,"predador","MOEDAS",2,3));
        assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,item,0,"rubi","GEMA",2,3));
        var op=UUID.randomUUID();var encanto=s.executar(op,v,item,-1,"vitalidade","MOEDAS",2,3);assertEquals(antes.getMoedas()-100,encanto.getMoedas());
        assertTrue(suspenso.executar(op,v,item,-1,"vitalidade","MOEDAS",2,3).isIdempotente());assertNull(outro.consultar(op));
        assertThrows(ConflitoException.class,()->s.executar(op,v,item,-1,"bastiao","MOEDAS",2,3));
        assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,item,-1,"vitalidade","MOEDAS",2,4));
        var g=s.executar(UUID.randomUUID(),v,item,0,"esmeralda","GEMA",2,4);
        assertEquals(0,g.getGemas());assertEquals(encanto.getMoedas(),g.getMoedas());assertEquals(0,s.cotar().getEstoque().get("esmeralda"));
        assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,item,0,"esmeralda","GEMA",2,5));
        assertThrows(ConflitoException.class,()->suspenso.executar(UUID.randomUUID(),v,item,-1,"bastiao","DIAMANTES",2,5));
        var cancelar=UUID.randomUUID();assertTrue(suspenso.abandonar(cancelar,v,item,-1,"bastiao","DIAMANTES",2,5).isAbandonada());assertThrows(ConflitoException.class,()->s.executar(cancelar,v,item,-1,"bastiao","DIAMANTES",2,5));
        var carga=reforco.carga(7,cat);assertEquals("vitalidade",carga.get("torso").getEncanto());assertEquals(List.of("esmeralda"),carga.get("torso").getGemas());
        var reg=new WilddrawEconomiaRegraV3Dados(named,json);var servidorV3=new WilddrawEconomiaProgressaoV3Servico(a,saves,dados,progresso,new WilddrawReplayEconomiaV3Client(json,"node","scripts/wilddraw-campanha-economia-v3-replay.cjs",cat),reg,reforco,cat,tx,json,clock);
        var t=servidorV3.emitir(UUID.randomUUID(),lease.getIdLease(),lease.getEpoch(),2);
        assertEquals(carga,t.getCarga());assertEquals(carga,servidorV3.consultar(t.getIdPartida()).getCarga());
        assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,item,-1,"bastiao","DIAMANTES",2,5));
        assertEquals(5,dados.carteira(7).getRevisao());assertEquals(0,outro.cotar().getEstoque().get("esmeralda"));
    }
    private static AutorizacaoService auth(long id,Clock c){var a=mock(AutorizacaoService.class);var u=new UsuarioAutenticado(id,null,null,null,0,c.instant());when(a.exigir(Modulo.GAMES,Acao.LEITURA)).thenReturn(u);when(a.exigir(Modulo.GAMES,Acao.ESCRITA)).thenReturn(u);return a;}
}
