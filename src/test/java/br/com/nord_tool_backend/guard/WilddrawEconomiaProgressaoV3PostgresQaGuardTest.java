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

@EnabledIfEnvironmentVariable(named="WILDDRAW_V3_LIFECYCLE_QA",matches="true")
/** Guarda opt-in de fronteira transacional: autoridade, isolamento ou idempotência em PostgreSQL descartável. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawEconomiaProgressaoV3PostgresQaGuardTest {
    @Test void ticketCongelaCargaERecebeSomenteResultadoDoReplay()throws Exception {
        var ds=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:55476/wilddraw_v3_lifecycle_qa","qa_wilddraw","");
        var jdbc=new JdbcTemplate(ds);
        assertEquals("wilddraw_v3_lifecycle_qa",jdbc.queryForObject("SELECT current_database()",String.class));
        assertTrue(jdbc.queryForObject("SHOW data_directory",String.class).replace('\\','/').endsWith("/nord-work/wd-save-q106-db-20261228/cluster"));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_campanha",Long.class));
        var named=new NamedParameterJdbcTemplate(ds);var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
        var json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();var clock=Clock.fixed(Instant.parse("2026-12-28T15:00:00Z"),ZoneOffset.UTC);
        var saves=new WilddrawSaveDados(named);var dados=new WilddrawEconomiaDados(named);var pro=new WilddrawEconomiaProgressaoDados(named,json);
        var regras=new WilddrawEconomiaRegraV3Dados(named,json);var ref=new WilddrawReforcoOficialDados(named);
        var cat=new WilddrawCatalogoEconomiaV3(json,"scripts/wilddraw-catalogo-economia-v3.json");
        var replay=new WilddrawReplayEconomiaV3Client(json,"node","scripts/wilddraw-campanha-economia-v3-replay.cjs",cat);
        var auth7=auth(7,clock);var auth8=auth(8,clock);
        var s=new WilddrawEconomiaProgressaoV3Servico(auth7,saves,dados,pro,replay,regras,ref,cat,tx,json,clock);
        var outro=new WilddrawEconomiaProgressaoV3Servico(auth8,saves,dados,pro,replay,regras,ref,cat,tx,json,clock);
        var save=new WilddrawSaveServico(auth7,saves,tx,json,clock);
        var l=save.assumir(UUID.randomUUID(),0,false);
        var base=new WilddrawEconomiaServico(auth7,saves,dados,new WilddrawReplayEconomiaClient(json,"node","scripts/wilddraw-campanha-economia-replay.cjs"),tx,json,clock);
        tx.execute(st->{saves.bloquear(7);pro.iniciar(7,99,clock.instant());dados.bloquearCarteira(7);assertTrue(dados.atualizarCarteira(7,0,new WilddrawEconomiaDados.Carteira(0,5000,50)));return null;});
        // Uma tentativa V2 aberta antes da migracao chega a V3 sem perder tipo,
        // carga ou UUID; a rota de recuperacao permanece com emissao desligada.
        var v2=new WilddrawEconomiaProgressaoServico(auth7,saves,dados,pro,
            new WilddrawReplayEconomiaV2Client(json,"node","scripts/wilddraw-campanha-economia-v2-replay.cjs"),tx,json,clock);
        var versoes=new WilddrawEconomiaVersoesServico(auth7,saves,dados,v2,s,tx,true);
        var recuperacao=new WilddrawEconomiaVersoesServico(auth7,saves,dados,v2,s,tx,false);
        var opV2=UUID.randomUUID();var t2=v2.emitir(opV2,l.getIdLease(),l.getEpoch(),1);
        assertEquals(t2,versoes.aberta());assertEquals(t2,recuperacao.consultarOperacao(opV2));
        assertEquals(t2,recuperacao.emitir(opV2,l.getIdLease(),l.getEpoch(),1));
        assertThrows(ConflitoException.class,()->versoes.emitir(UUID.randomUUID(),l.getIdLease(),l.getEpoch(),1));
        base.cancelar(t2.getIdPartida(),l.getIdLease(),l.getEpoch());assertNull(versoes.aberta());
        assertThrows(ConflitoException.class,()->recuperacao.emitir(UUID.randomUUID(),l.getIdLease(),l.getEpoch(),1));
        var reforco=new WilddrawReforcoOficialServico(auth7,saves,dados,pro,ref,cat,tx,clock);
        for(int i=0;i<5;i++)reforco.executar(UUID.randomUUID(),"reforco-v1","inicio:arco-freixo","MOEDAS",i,i);
        for(int i=0;i<3;i++)reforco.executar(UUID.randomUUID(),"reforco-v1","inicio:gibao-couro","MOEDAS",i,5+i);
        assertThrows(ConflitoException.class,()->v2.emitir(UUID.randomUUID(),l.getIdLease(),l.getEpoch(),1));
        assertThrows(ConflitoException.class,()->base.emitir(UUID.randomUUID(),l.getIdLease(),l.getEpoch()));
        var op=UUID.randomUUID();var t=(WilddrawEconomiaProgressaoV3Servico.TicketV3)versoes.emitir(op,l.getIdLease(),l.getEpoch(),1);
        assertEquals(t,recuperacao.aberta());assertEquals(t,recuperacao.emitir(op,l.getIdLease(),l.getEpoch(),1));
        assertEquals(5,t.getCarga().get("arco").getNivel());assertEquals(3,t.getCarga().get("torso").getNivel());
        assertEquals(t,s.consultarOperacao(op));assertEquals(t,s.emitir(op,l.getIdLease(),l.getEpoch(),1));assertEquals(t,s.aberta());assertNull(outro.aberta());
        assertThrows(EntradaInvalidaException.class,()->outro.consultar(t.getIdPartida()));
        assertThrows(ConflitoException.class,()->s.emitir(UUID.randomUUID(),l.getIdLease(),l.getEpoch(),1));
        assertThrows(ConflitoException.class,()->reforco.executar(UUID.randomUUID(),"reforco-v1","inicio:manto-viajante","MOEDAS",0,8));
        base.cancelar(t.getIdPartida(),l.getIdLease(),l.getEpoch());assertNull(s.aberta());
        // A fixture e o replay completo do motor real, com UUID e seed
        // congelados exclusivamente pela bancada de teste, nao pelo cliente.
        UUID id=UUID.fromString("12345678-90ab-cdef-1234-567890ab0002");
        var anterior=dados.carteira(7);
        tx.execute(st->{saves.bloquear(7);pro.campanha(7,true).orElseThrow();
            var p=new WilddrawEconomiaDados.Partida(id,7,UUID.randomUUID(),l.getEpoch(),l.getIdLease(),"campanha-aprimorada-v3",99,102,"ABERTA",null);
            dados.inserir(p,clock.instant());regras.inserir(7,id,new WilddrawEconomiaRegraV3Dados.Regra(1,"jardim",false,ref.carga(7,cat),pro.vagas(7)));return null;});
        tools.jackson.databind.JsonNode q;
        try(var in=getClass().getResourceAsStream("/wilddraw-economia-v3-replay.json")){assertNotNull(in);q=json.readTree(in).get("quadros");}
        base.guardarPrefixo(id,l.getIdLease(),l.getEpoch(),UUID.randomUUID(),0,true,q);
        assertEquals(anterior,dados.carteira(7));
        assertThrows(ConflitoException.class,()->base.liquidar(id,l.getIdLease(),l.getEpoch(),q));
        var pago=(WilddrawEconomiaProgressaoV3Servico.LiquidacaoV2)recuperacao.liquidar(id,l.getIdLease(),l.getEpoch(),q);
        assertFalse(pago.isIdempotente());assertEquals(anterior.getMoedas()+1156,pago.getMoedas());assertEquals(anterior.getDiamantes()+12,pago.getDiamantes());
        assertEquals(0,pago.getXpJornada());assertEquals(1,pago.getCapituloLiberado());assertEquals(3,pago.getResultado().path("loot").size());
        assertEquals(10,pro.itens(7).size());assertEquals(3,pro.itens(7).stream().filter(i->i.getOrigem().equals("LOOT")).count());
        assertTrue(s.liquidar(id,l.getIdLease(),l.getEpoch(),q).isIdempotente());assertEquals(pago.getResultado(),((WilddrawEconomiaProgressaoV3Servico.LiquidacaoV2)recuperacao.consultarRecibo(id)).getResultado());
        assertEquals(1L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_recibo_v2",Long.class));assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_prefixo",Long.class));
        assertThrows(ConflitoException.class,()->s.liquidar(id,l.getIdLease(),l.getEpoch(),json.readTree("[[1,0,0,0,null,false]]")));
        assertThrows(EntradaInvalidaException.class,()->outro.consultarRecibo(id));assertNull(outro.consultarOperacao(op));
    }
    private static AutorizacaoService auth(long id,Clock c){var a=mock(AutorizacaoService.class);var u=new UsuarioAutenticado(id,null,null,null,0,c.instant());when(a.exigir(Modulo.GAMES,Acao.LEITURA)).thenReturn(u);when(a.exigir(Modulo.GAMES,Acao.ESCRITA)).thenReturn(u);return a;}
}