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

@EnabledIfEnvironmentVariable(named="WILDDRAW_FORJA_REGIONAL_QA",matches="true")
/** Guarda opt-in de fronteira transacional: autoridade, isolamento ou idempotência em PostgreSQL descartável. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawForjaRegionalPostgresQaGuardTest {
    @Test void forjaOficialDescobertaMateriaisPosseReciboECompatibilidade()throws Exception{
        var ds=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:55476/wilddraw_forja_regional_qa","qa_wilddraw","");var jdbc=new JdbcTemplate(ds);
        assertEquals("wilddraw_forja_regional_qa",jdbc.queryForObject("SELECT current_database()",String.class));
        assertTrue(jdbc.queryForObject("SHOW data_directory",String.class).replace('\\','/').endsWith("/nord-work/wd-save-q106-db-20261228/cluster"));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_campanha",Long.class));
        var named=new NamedParameterJdbcTemplate(ds);var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));var json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
        var saves=new WilddrawSaveDados(named);var dados=new WilddrawEconomiaDados(named);var progresso=new WilddrawEconomiaProgressaoDados(named,json);
        var cat=new WilddrawCatalogoEconomiaV3(json,"scripts/wilddraw-catalogo-economia-v3.json");var cat2=new WilddrawCatalogoEconomiaV2(json,"scripts/wilddraw-catalogo-economia-v2.json");
        var clock=Clock.fixed(Instant.parse("2026-12-28T15:00:00Z"),ZoneOffset.UTC);var a=auth(7,clock);var dadosForja=new WilddrawForjaRegionalDados(named);var loja=new WilddrawLojaOficialDados(named);
        var s=new WilddrawForjaRegionalServico(a,saves,dados,progresso,dadosForja,loja,cat,tx,clock,true);
        var outro=new WilddrawForjaRegionalServico(auth(8,clock),saves,dados,progresso,dadosForja,loja,cat,tx,clock,true);
        var suspenso=new WilddrawForjaRegionalServico(a,saves,dados,progresso,dadosForja,loja,cat,tx,clock,false);
        var lease=new WilddrawSaveServico(a,saves,tx,json,clock).assumir(UUID.randomUUID(),0,false);
        var replay=new WilddrawReplayEconomiaV2Client(json,"node","scripts/wilddraw-campanha-economia-v2-replay.cjs");
        var base=new WilddrawEconomiaServico(a,saves,dados,new WilddrawReplayEconomiaClient(json,"node","scripts/wilddraw-campanha-economia-replay.cjs"),tx,json,clock);
        var v2=new WilddrawEconomiaProgressaoServico(a,saves,dados,progresso,replay,tx,json,clock);
        String v=WilddrawForjaRegionalServico.VERSAO; UUID id=UUID.fromString("12345678-90ab-cdef-1234-567890ab0002");
        tx.execute(st->{saves.bloquear(7);progresso.iniciar(7,99,clock.instant());return null;});
        assertEquals(20,s.cotar().getReceitas().size());assertFalse(s.cotar().getReceitas().stream().anyMatch(WilddrawForjaRegionalServico.Oferta::isDescoberta));
        assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,"jardim",0));
        tx.execute(st->{saves.bloquear(7);dados.inserir(new WilddrawEconomiaDados.Partida(id,7,UUID.randomUUID(),lease.getEpoch(),lease.getIdLease(),WilddrawReplayEconomiaV2Client.VERSAO,99,102,"ABERTA",null),clock.instant());
            progresso.inserirRegra(7,id,new WilddrawEconomiaProgressaoDados.Regra(1,"jardim",false,progresso.carga(7),progresso.vagas(7)));return null;});
        assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,"jardim",0));
        tools.jackson.databind.JsonNode q;try(var in=getClass().getResourceAsStream("/wilddraw-economia-v2-replay.json")){assertNotNull(in);q=json.readTree(in).get("quadros");}
        base.guardarPrefixo(id,lease.getIdLease(),lease.getEpoch(),UUID.randomUUID(),0,true,q);
        var pago=v2.liquidar(id,lease.getIdLease(),lease.getEpoch(),q);assertEquals(1,pago.getRevisaoCarteira());
        assertTrue(s.cotar().getReceitas().stream().filter(x->x.getBioma().equals("jardim")).findFirst().orElseThrow().isDescoberta());
        assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,"jardim",1));
        // Fixture isolada de materiais: comprova CAS e rollback independente do sorteio de saque.
        jdbc.update("INSERT INTO wilddraw_economia_material VALUES(7,'fragmento:jardim',2),(7,'sucata-comum',1),(7,'fragmento:geada',2)");
        assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,"geada",1));
        assertThrows(ConflitoException.class,()->suspenso.executar(UUID.randomUUID(),v,"jardim",1));
        UUID op=UUID.randomUUID();var r=s.executar(op,v,"jardim",1);
        assertEquals("forjado-jardim",r.getFicha());assertEquals("forja-regional:"+op,r.getItem());
        assertEquals(0,r.getFragmentos());assertEquals(0,r.getSucata());assertEquals(pago.getMoedas(),r.getMoedas());assertEquals(pago.getDiamantes(),r.getDiamantes());assertEquals(2,r.getRevisaoCarteira());
        assertTrue(suspenso.executar(op,v,"jardim",1).isIdempotente());assertNull(outro.consultar(op));
        assertThrows(ConflitoException.class,()->s.executar(op,v,"geada",1));assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,"jardim",1));
        var cancel=UUID.randomUUID();assertTrue(suspenso.abandonar(cancel,v,"jardim",2).isAbandonada());assertThrows(ConflitoException.class,()->s.executar(cancel,v,"jardim",2));
        var eq2=new WilddrawEconomiaEquipamentoServico(a,saves,dados,progresso,cat2,tx);
        var eq3=new WilddrawEconomiaEquipamentoServico(a,saves,dados,progresso,cat,tx);
        assertThrows(ConflitoException.class,()->eq2.equipar("amuleto",r.getItem()));assertThrows(ConflitoException.class,()->eq3.equipar("arco",r.getItem()));
        assertEquals("forjado-jardim",eq3.equipar("amuleto",r.getItem()).get("amuleto"));assertTrue(dados.exigeV3(7));
        assertThrows(ConflitoException.class,()->v2.emitir(UUID.randomUUID(),lease.getIdLease(),lease.getEpoch(),1));
        var ref=new WilddrawReforcoOficialDados(named);assertEquals("forjado-jardim",ref.carga(7,cat).get("amuleto").getFicha());
        eq3.desequipar("amuleto");assertEquals("DEPOSITO",eq3.mover(r.getItem(),"DEPOSITO").getLocal());assertEquals("BOLSA",eq3.mover(r.getItem(),"BOLSA").getLocal());
        var desc=new WilddrawDescarteOficialServico(a,saves,dados,progresso,new WilddrawDescarteOficialDados(named),cat2,tx,clock);
        assertThrows(ConflitoException.class,()->desc.executar(UUID.randomUUID(),"descarte-v1","DESMONTAR",r.getItem(),2));
        assertEquals(2,dados.carteira(7).getRevisao());assertEquals(2,dadosForja.materiais(7).get("fragmento:geada"));
    }
    private static AutorizacaoService auth(long id,Clock c){var a=mock(AutorizacaoService.class);var u=new UsuarioAutenticado(id,null,null,null,0,c.instant());when(a.exigir(Modulo.GAMES,Acao.LEITURA)).thenReturn(u);when(a.exigir(Modulo.GAMES,Acao.ESCRITA)).thenReturn(u);return a;}
}
