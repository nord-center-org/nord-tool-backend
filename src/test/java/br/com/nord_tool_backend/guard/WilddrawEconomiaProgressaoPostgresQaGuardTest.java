package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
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
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="WILDDRAW_PROGRESSAO_QA",matches="true")
/** Guarda opt-in de fronteira transacional: autoridade, isolamento ou idempotência em PostgreSQL descartável. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawEconomiaProgressaoPostgresQaGuardTest {
    @Test void progressoOficialComLootEConclusaoUmaVez()throws Exception{
        var ds=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:55476/wilddraw_v2_qa","qa_wilddraw","");
        var jdbc=new JdbcTemplate(ds);
        assertEquals("wilddraw_v2_qa",jdbc.queryForObject("SELECT current_database()",String.class));
        assertTrue(jdbc.queryForObject("SHOW data_directory",String.class).replace('\\','/').endsWith("/nord-work/wd-save-q106-db-20261228/cluster"));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_campanha",Long.class));
        var json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();var named=new NamedParameterJdbcTemplate(ds);var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
        var saves=new WilddrawSaveDados(named);var dados=new WilddrawEconomiaDados(named);var progresso=new WilddrawEconomiaProgressaoDados(named,json);
        var replay=new WilddrawReplayEconomiaV2Client(json,"node","scripts/wilddraw-campanha-economia-v2-replay.cjs");
        var v1=new WilddrawReplayEconomiaClient(json,"node","scripts/wilddraw-campanha-economia-replay.cjs");
        var clock=Clock.fixed(Instant.parse("2026-12-28T15:00:00Z"),ZoneOffset.UTC);
        var a=auth(7,clock);var save7=new WilddrawSaveServico(a,saves,tx,json,clock);var l7=save7.assumir(UUID.randomUUID(),0,false);
        var s7=new WilddrawEconomiaProgressaoServico(a,saves,dados,progresso,replay,tx,json,clock);var b7=new WilddrawEconomiaServico(a,saves,dados,v1,tx,json,clock);
        assertThrows(ConflitoException.class,()->s7.emitir(UUID.randomUUID(),l7.getIdLease(),l7.getEpoch(),2));assertTrue(progresso.campanha(7,false).isEmpty());
        var op=UUID.randomUUID();var t7=s7.emitir(op,l7.getIdLease(),l7.getEpoch(),1);
        assertEquals(t7,s7.consultarOperacao(op));assertNull(s7.consultarOperacao(UUID.randomUUID()));
        var outraConta=auth(8,clock);var consulta8=new WilddrawEconomiaProgressaoServico(outraConta,saves,dados,progresso,replay,tx,json,clock);
        assertNull(consulta8.consultarOperacao(op));assertEquals(0,dados.carteira(7).getRevisao());
        assertEquals(t7,s7.emitir(op,l7.getIdLease(),l7.getEpoch(),1));assertEquals("campanha-loot-v2",t7.getVersao());
        assertEquals("jardim",t7.getBioma());assertEquals(WilddrawEconomiaProgressaoDados.CARGA_INICIAL,t7.getCarga());assertEquals(473,t7.getVagasLoot());
        assertFalse(t7.isRepeticao());assertEquals(7,progresso.itens(7).size());assertEquals(0,dados.carteira(7).getRevisao());
        assertThrows(ConflitoException.class,()->s7.emitir(op,l7.getIdLease(),l7.getEpoch(),2));
        b7.cancelar(t7.getIdPartida(),l7.getIdLease(),l7.getEpoch());assertNull(b7.aberta());
        var c=auth(9,clock);var save9=new WilddrawSaveServico(c,saves,tx,json,clock);var l9=save9.assumir(UUID.randomUUID(),0,false);
        var s9=new WilddrawEconomiaProgressaoServico(c,saves,dados,progresso,replay,tx,json,clock);
        var b9=new WilddrawEconomiaServico(c,saves,dados,v1,tx,json,clock);
        UUID id=UUID.fromString("12345678-90ab-cdef-1234-567890ab0002");
        // Ticket com sementes do replay sintético real; não é uma rota que aceite sementes do jogador.
        tx.execute(st->{saves.bloquear(9);progresso.iniciar(9,99,clock.instant());
            dados.inserir(new WilddrawEconomiaDados.Partida(id,9,UUID.randomUUID(),l9.getEpoch(),l9.getIdLease(),WilddrawReplayEconomiaV2Client.VERSAO,99,102,"ABERTA",null),clock.instant());
            progresso.inserirRegra(9,id,new WilddrawEconomiaProgressaoDados.Regra(1,"jardim",false,progresso.carga(9),progresso.vagas(9)));return null;});
        tools.jackson.databind.JsonNode quadros;
        try(var in=getClass().getResourceAsStream("/wilddraw-economia-v2-replay.json")){assertNotNull(in);quadros=json.readTree(in).get("quadros");}
        b9.guardarPrefixo(id,l9.getIdLease(),l9.getEpoch(),UUID.randomUUID(),0,true,quadros);
        assertEquals(0,dados.carteira(9).getRevisao());assertEquals(0,progresso.campanha(9,false).orElseThrow().getXp());
        assertThrows(ConflitoException.class,()->b9.liquidar(id,l9.getIdLease(),l9.getEpoch(),quadros));
        var outro=auth(8,clock);var s8=new WilddrawEconomiaProgressaoServico(outro,saves,dados,progresso,replay,tx,json,clock);
        assertThrows(EntradaInvalidaException.class,()->s8.consultar(id));
        var pago=s9.liquidar(id,l9.getIdLease(),l9.getEpoch(),quadros);
        assertFalse(pago.isIdempotente());assertEquals(1,pago.getRevisaoRecibo());assertEquals(1572,pago.getMoedas());assertEquals(9,pago.getDiamantes());
        assertEquals(6,pago.getXpJornada());assertEquals(2,pago.getCapituloLiberado());
        assertEquals(5,pago.getResultado().path("loot").size());
        assertEquals(13,progresso.itens(9).size());assertEquals(5,progresso.itens(9).stream().filter(i->i.getOrigem().equals("LOOT")).count());
        assertEquals(1,progresso.itens(9).stream().filter(i->i.getOrigem().equals("CAPITULO")).count());
        assertTrue(progresso.capitulo(9,1).orElseThrow().isConcluido());assertEquals("bosque-invertido",progresso.capitulo(9,2).orElseThrow().getBioma());
        assertEquals("jardim",WilddrawEconomiaProgressaoDados.proximoBioma(0xffffffffL,2,"cratera-rubra"));assertEquals("cratera-rubra",WilddrawEconomiaProgressaoDados.proximoBioma(0,1000000,"geada"));
        var rep=s9.liquidar(id,l9.getIdLease(),l9.getEpoch(),quadros);assertTrue(rep.isIdempotente());assertEquals(pago.getResultado(),rep.getResultado());assertEquals(1572,rep.getMoedas());
        assertEquals(1L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_recibo_v2",Long.class));assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_prefixo",Long.class));
        assertThrows(ConflitoException.class,()->s9.liquidar(id,l9.getIdLease(),l9.getEpoch(),json.readTree("[[1,0,0,0,null,false]]")));
        assertThrows(EntradaInvalidaException.class,()->s8.liquidar(id,l9.getIdLease(),l9.getEpoch(),quadros));assertTrue(progresso.campanha(8,false).isEmpty());
        var catalogo=new WilddrawCatalogoEconomiaV2(json,"scripts/wilddraw-catalogo-economia-v2.json");
        var equip9=new WilddrawEconomiaEquipamentoServico(c,saves,dados,progresso,catalogo,tx);
        var equip8=new WilddrawEconomiaEquipamentoServico(outro,saves,dados,progresso,catalogo,tx);
        var arco=progresso.itens(9).stream().filter(i->i.getFicha().equals("arco-raiz-antiga")).findFirst().orElseThrow();
        var manto=progresso.itens(9).stream().filter(i->i.getFicha().equals("manto-espinheiro")).findFirst().orElseThrow();
        assertThrows(EntradaInvalidaException.class,()->equip8.equipar("arco",arco.getId()));
        assertThrows(ConflitoException.class,()->equip9.equipar("torso",arco.getId()));
        assertEquals("arco-raiz-antiga",equip9.equipar("arco",arco.getId()).get("arco"));
        assertEquals("arco-raiz-antiga",equip9.equipar("arco",arco.getId()).get("arco"));
        assertThrows(ConflitoException.class,()->equip9.equipar("armaReserva",arco.getId()));
        assertThrows(ConflitoException.class,()->equip9.mover(arco.getId(),"DEPOSITO"));
        assertEquals("DEPOSITO",equip9.mover(manto.getId(),"DEPOSITO").getLocal());
        assertThrows(ConflitoException.class,()->equip9.equipar("manto",manto.getId()));
        assertEquals("BOLSA",equip9.mover(manto.getId(),"BOLSA").getLocal());
        assertEquals("manto-espinheiro",equip9.equipar("manto",manto.getId()).get("manto"));
        var antiga=s9.emitir(UUID.randomUUID(),l9.getIdLease(),l9.getEpoch(),1);assertTrue(antiga.isRepeticao());assertEquals(99,antiga.getRaiz());assertEquals("jardim",antiga.getBioma());b9.cancelar(antiga.getIdPartida(),l9.getIdLease(),l9.getEpoch());
        var nova=s9.emitir(UUID.randomUUID(),l9.getIdLease(),l9.getEpoch(),2);assertFalse(nova.isRepeticao());assertEquals(99,nova.getRaiz());assertEquals("bosque-invertido",nova.getBioma());assertEquals("arco-raiz-antiga",nova.getCarga().get("arco"));assertEquals("manto-espinheiro",nova.getCarga().get("manto"));assertThrows(ConflitoException.class,()->equip9.desequipar("manto"));
        assertEquals(1572,dados.carteira(9).getMoedas()); assertEquals(6,progresso.campanha(9,false).orElseThrow().getXp());assertEquals(13,progresso.itens(9).size());
    }
    private static AutorizacaoService auth(long id,Clock c){
        var a=mock(AutorizacaoService.class);var u=new UsuarioAutenticado(id,null,null,null,0,c.instant());
        when(a.exigir(Modulo.GAMES,Acao.LEITURA)).thenReturn(u);when(a.exigir(Modulo.GAMES,Acao.ESCRITA)).thenReturn(u);return a;
    }
}
