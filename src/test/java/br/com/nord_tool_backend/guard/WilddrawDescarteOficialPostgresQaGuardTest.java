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
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="WILDDRAW_DESCARTE_QA",matches="true")
/** Guarda opt-in de fronteira transacional: autoridade, isolamento ou idempotência em PostgreSQL descartável. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawDescarteOficialPostgresQaGuardTest {
    @Test void protegePosseERecibosComCarteiraAtomica()throws Exception{
        var ds=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:55476/wilddraw_descarte_qa","qa_wilddraw","");var jdbc=new JdbcTemplate(ds);
        assertEquals("wilddraw_descarte_qa",jdbc.queryForObject("SELECT current_database()",String.class));
        assertTrue(jdbc.queryForObject("SHOW data_directory",String.class).replace('\\','/').endsWith("/nord-work/wd-save-q106-db-20261228/cluster"));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_campanha",Long.class));
        var named=new NamedParameterJdbcTemplate(ds);var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));var json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
        var saves=new WilddrawSaveDados(named);var dados=new WilddrawEconomiaDados(named);var progresso=new WilddrawEconomiaProgressaoDados(named,json);
        var catalogo=new WilddrawCatalogoEconomiaV2(json,"scripts/wilddraw-catalogo-economia-v2.json");
        var clock=Clock.fixed(Instant.parse("2026-12-28T15:00:00Z"),ZoneOffset.UTC);var d=LocalDate.parse("2026-12-28");
        var loja=new WilddrawLojaOficialServico(auth(7),saves,dados,progresso,new WilddrawLojaOficialDados(named),catalogo,tx,clock,true);
        var desc=new WilddrawDescarteOficialDados(named);var s=new WilddrawDescarteOficialServico(auth(7),saves,dados,progresso,desc,catalogo,tx,clock);
        var outro=new WilddrawDescarteOficialServico(auth(8),saves,dados,progresso,desc,catalogo,tx,clock);
        var eq=new WilddrawEconomiaEquipamentoServico(auth(7),saves,dados,progresso,catalogo,tx);
        var v=WilddrawDescarteOficialServico.VERSAO;
        tx.execute(st->{saves.bloquear(7);progresso.iniciar(7,99,clock.instant());dados.bloquearCarteira(7);assertTrue(dados.atualizarCarteira(7,0,new WilddrawEconomiaDados.Carteira(0,1000,7)));return null;});
        var compra=loja.comprar(UUID.randomUUID(),"loja-base-v1",d,"manto-viajante",0);var id=compra.getItem();
        assertEquals(930,compra.getMoedas());assertEquals(1,s.cotar().getRevisaoCarteira());assertEquals(7,s.cotar().getItens().stream().filter(WilddrawDescarteOficialServico.Oferta::isProtegida).count());
        assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,"VENDER","inicio:arco-freixo",1));
        assertThrows(EntradaInvalidaException.class,()->outro.favoritar(id,true));
        assertTrue(s.favoritar(id,true).isFavorito());assertTrue(s.cotar().getItens().stream().filter(i->i.getItem().equals(id)).findFirst().orElseThrow().isProtegida());
        assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,"DESMONTAR",id,1));s.favoritar(id,false);
        eq.equipar("manto",id);assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,"VENDER",id,1));eq.equipar("manto","inicio:manto-viajante");
        var op=UUID.randomUUID();var pool=Executors.newFixedThreadPool(2);try{
            var start=new CountDownLatch(1);Callable<WilddrawDescarteOficialServico.Recibo> w=()->{start.await();return s.executar(op,v,"VENDER",id,1);};
            var a=pool.submit(w);var b=pool.submit(w);start.countDown();var rr=a.get(20,TimeUnit.SECONDS);var r=b.get(20,TimeUnit.SECONDS);
            assertEquals(958,r.getMoedas());assertEquals(28,r.getCredito());assertEquals(2,r.getRevisaoCarteira());assertNotEquals(rr.isIdempotente(),r.isIdempotente());
        }finally{pool.shutdownNow();}
        assertNull(outro.consultar(op));assertEquals(958,s.consultar(op).getMoedas());
        assertTrue(loja.comprar(compra.getOperacao(),"loja-base-v1",d,"manto-viajante",0).isIdempotente());
        assertTrue(progresso.item(7,id).isEmpty());assertThrows(ConflitoException.class,()->s.executar(op,v,"DESMONTAR",id,1));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->jdbc.update("INSERT INTO wilddraw_economia_item(id_usuario,cd_item,cd_ficha,cd_origem,cd_local,dh_criacao) VALUES(7,?,'manto-viajante','COMPRA','BOLSA',now())",id));
        var segunda=loja.comprar(UUID.randomUUID(),"loja-base-v1",d,"arco-freixo",2);var id2=segunda.getItem();assertEquals(868,segunda.getMoedas());
        var abandono=UUID.randomUUID();assertTrue(s.abandonar(abandono,v,"DESMONTAR",id2,3).isAbandonada());assertThrows(ConflitoException.class,()->s.executar(abandono,v,"DESMONTAR",id2,3));
        var rec=s.executar(UUID.randomUUID(),v,"DESMONTAR",id2,3);assertEquals("sucata-comum",rec.getMaterial());assertEquals(1,rec.getQuantidade());assertEquals(868,rec.getMoedas());assertEquals(4,rec.getRevisaoCarteira());
        assertEquals(1,s.cotar().getMateriais().get("sucata-comum"));assertTrue(progresso.item(7,id2).isEmpty());
        // Fixture JDBC de posse ja concedida. Nenhuma conclusao de gameplay e alegada neste teste.
        UUID partida=UUID.randomUUID();
        tx.execute(st->{saves.bloquear(7);progresso.campanha(7,true).orElseThrow();
            var ticket=new WilddrawEconomiaDados.Partida(partida,7,UUID.randomUUID(),1,UUID.randomUUID(),"campanha-loot-v2",99,102,"ABERTA",null);dados.inserir(ticket,clock.instant());return null;});
        assertThrows(ConflitoException.class,()->s.favoritar("inicio:manto-viajante",true));
        tx.execute(st->{saves.bloquear(7);progresso.campanha(7,true).orElseThrow();assertTrue(dados.finalizar(7,partida,"b".repeat(64),clock.instant()));
            progresso.inserirItem(7,partida,"loot:fixture:elite","manto-espinheiro","LOOT",clock.instant());
            progresso.inserirItem(7,partida,"loot:fixture:chefe","arco-raiz-antiga","LOOT",clock.instant());return null;});
        assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,"VENDER","loot:fixture:chefe",4));
        jdbc.update("INSERT INTO wilddraw_economia_material(id_usuario,cd_material,nr_quantidade) VALUES(7,'fragmento:jardim',99)");
        assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,"DESMONTAR","loot:fixture:elite",4));
        assertTrue(progresso.item(7,"loot:fixture:elite").isPresent());assertEquals(4,s.cotar().getRevisaoCarteira());
        jdbc.update("UPDATE wilddraw_economia_material SET nr_quantidade=98 WHERE id_usuario=7 AND cd_material='fragmento:jardim'");
        var regional=s.executar(UUID.randomUUID(),v,"DESMONTAR","loot:fixture:elite",4);
        assertEquals("fragmento:jardim",regional.getMaterial());assertEquals(99,regional.getQuantidade());assertEquals(5,regional.getRevisaoCarteira());
        assertTrue(progresso.item(7,"loot:fixture:elite").isEmpty());assertTrue(progresso.item(7,"loot:fixture:chefe").isPresent());
        assertEquals(0,outro.cotar().getItens().size());assertEquals(0,outro.cotar().getMoedas());
    }
    private static AutorizacaoService auth(long id){var a=mock(AutorizacaoService.class);var u=new UsuarioAutenticado(id,null,null,null,0,Instant.now());when(a.exigir(Modulo.GAMES,Acao.LEITURA)).thenReturn(u);when(a.exigir(Modulo.GAMES,Acao.ESCRITA)).thenReturn(u);return a;}
}
