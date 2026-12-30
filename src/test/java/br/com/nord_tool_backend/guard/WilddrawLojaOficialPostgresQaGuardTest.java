package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.*;
import br.com.nord_tool_backend.security.*;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="WILDDRAW_LOJA_QA",matches="true")
/** Guarda opt-in de fronteira transacional: autoridade, isolamento ou idempotência em PostgreSQL descartável. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawLojaOficialPostgresQaGuardTest {
    @Test void compraAtomicaEstoqueDiaCasEIsolamento()throws Exception{
        var ds=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:55476/wilddraw_v2_qa","qa_wilddraw","");var jdbc=new JdbcTemplate(ds);
        assertEquals("wilddraw_v2_qa",jdbc.queryForObject("SELECT current_database()",String.class));
        assertTrue(jdbc.queryForObject("SHOW data_directory",String.class).replace('\\','/').endsWith("/nord-work/wd-save-q106-db-20261228/cluster"));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_campanha",Long.class));
        var named=new NamedParameterJdbcTemplate(ds);var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));var json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
        var saves=new WilddrawSaveDados(named);var dados=new WilddrawEconomiaDados(named);var progresso=new WilddrawEconomiaProgressaoDados(named,json);var loja=new WilddrawLojaOficialDados(named);
        var instant=new AtomicReference<>(Instant.parse("2026-12-29T02:59:00Z"));var clock=new Clock(){public ZoneId getZone(){return ZoneOffset.UTC;}public Clock withZone(ZoneId z){return Clock.fixed(instant(),z);}public Instant instant(){return instant.get();}};
        var catalogo=new WilddrawCatalogoEconomiaV2(json,"scripts/wilddraw-catalogo-economia-v2.json");
        var s=new WilddrawLojaOficialServico(auth(7),saves,dados,progresso,loja,catalogo,tx,clock);var outro=new WilddrawLojaOficialServico(auth(8),saves,dados,progresso,loja,catalogo,tx,clock);
        assertFalse(s.cotar().isLiberada());assertEquals(0,s.cotar().getMoedas());assertNull(outro.consultar(UUID.randomUUID()));
        tx.execute(st->{saves.bloquear(7);progresso.iniciar(7,99,instant.get());dados.bloquearCarteira(7);assertTrue(dados.atualizarCarteira(7,0,new WilddrawEconomiaDados.Carteira(0,1000,7)));return null;});
        var dia=LocalDate.parse("2026-12-28");var v=WilddrawLojaOficialServico.VERSAO;var op=UUID.randomUUID();
        assertEquals(dia.toString(),s.cotar().getDia());assertEquals(7,s.cotar().getOfertas().size());assertTrue(s.cotar().isLiberada());
        var r=s.comprar(op,v,dia,"arco-freixo",0);assertEquals(90,r.getPreco());assertEquals(910,r.getMoedas());assertEquals(7,r.getDiamantes());assertEquals(1,r.getRevisaoCarteira());assertEquals(2,r.getRestante());
        assertEquals("COMPRA",progresso.item(7,r.getItem()).orElseThrow().getOrigem());assertEquals("arco-freixo",progresso.item(7,r.getItem()).orElseThrow().getFicha());assertNull(outro.consultar(op));
        assertTrue(s.comprar(op,v,dia,"arco-freixo",0).isIdempotente());assertTrue(s.consultar(op).isIdempotente());assertEquals(910,dados.carteira(7).getMoedas());
        assertThrows(ConflitoException.class,()->s.comprar(op,v,dia,"capuz-linho",0));assertThrows(ConflitoException.class,()->s.comprar(UUID.randomUUID(),v,dia,"arco-freixo",0));
        assertThrows(EntradaInvalidaException.class,()->s.comprar(UUID.randomUUID(),v,dia,"arco-raiz-antiga",1));
        var pool=Executors.newFixedThreadPool(2);try{
            var start=new CountDownLatch(1);Callable<Boolean> worker=()->{start.await();try{s.comprar(UUID.randomUUID(),v,dia,"arco-freixo",1);return true;}catch(ConflitoException e){return false;}};
            var a=pool.submit(worker);var b=pool.submit(worker);start.countDown();assertNotEquals(a.get(20,TimeUnit.SECONDS),b.get(20,TimeUnit.SECONDS));
        }finally{pool.shutdownNow();}
        assertEquals(820,dados.carteira(7).getMoedas());assertEquals(2,dados.carteira(7).getRevisao());
        assertEquals(0,s.comprar(UUID.randomUUID(),v,dia,"arco-freixo",2).getRestante());assertThrows(ConflitoException.class,()->s.comprar(UUID.randomUUID(),v,dia,"arco-freixo",3));
        assertEquals(730,dados.carteira(7).getMoedas());assertEquals(10,progresso.itens(7).size());
        instant.set(Instant.parse("2026-12-29T03:00:00Z"));var amanha=dia.plusDays(1);assertEquals(amanha.toString(),s.cotar().getDia());assertThrows(ConflitoException.class,()->s.comprar(UUID.randomUUID(),v,dia,"arco-freixo",3));assertTrue(s.comprar(op,v,dia,"arco-freixo",0).isIdempotente());
        var colisao=UUID.randomUUID();jdbc.update("INSERT INTO wilddraw_economia_item(id_usuario,cd_item,cd_ficha,cd_origem,cd_local,dh_criacao) VALUES(7,?,'arco-freixo','COMPRA','BOLSA',now())","compra:"+colisao);
        assertThrows(DuplicateKeyException.class,()->s.comprar(colisao,v,amanha,"capuz-linho",3));assertEquals(730,dados.carteira(7).getMoedas());assertEquals(3,dados.carteira(7).getRevisao());assertNull(s.consultar(colisao));
        var p=new WilddrawEconomiaDados.Partida(UUID.randomUUID(),7,UUID.randomUUID(),1,UUID.randomUUID(),"campanha-loot-v2",99,102,"ABERTA",null);tx.execute(st->{saves.bloquear(7);dados.inserir(p,instant.get());return null;});
        assertFalse(s.cotar().isLiberada());assertThrows(ConflitoException.class,()->s.comprar(UUID.randomUUID(),v,amanha,"arco-freixo",3));assertTrue(s.comprar(op,v,dia,"arco-freixo",0).isIdempotente());tx.execute(st->{saves.bloquear(7);assertTrue(dados.cancelar(p,instant.get()));return null;});
        var r2=s.comprar(UUID.randomUUID(),v,amanha,"arco-freixo",3);assertEquals(2,r2.getRestante());assertEquals(640,r2.getMoedas());assertEquals(4,r2.getRevisaoCarteira());
        assertFalse(outro.cotar().isLiberada());assertEquals(0,outro.cotar().getMoedas());assertEquals(4L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_compra",Long.class));
        assertThrows(EntradaInvalidaException.class,()->outro.comprar(UUID.randomUUID(),v,amanha,"arco-freixo",0));assertNull(outro.consultar(r2.getOperacao()));
        var abandonado=UUID.randomUUID();assertNull(s.abandonar(abandonado,v,amanha,"capuz-linho",4).getRecibo());assertNull(s.abandonar(abandonado,v,amanha,"capuz-linho",4).getRecibo());
        assertThrows(ConflitoException.class,()->s.comprar(abandonado,v,amanha,"capuz-linho",4));assertThrows(ConflitoException.class,()->s.abandonar(abandonado,v,amanha,"arco-freixo",4));
        assertEquals(640,dados.carteira(7).getMoedas());assertNull(s.consultar(abandonado));assertTrue(s.abandonar(op,v,dia,"arco-freixo",0).getRecibo().isIdempotente());
        assertThrows(ConflitoException.class,()->s.abandonar(op,v,dia,"capuz-linho",0));
        var corrida=UUID.randomUUID();var concorrente=Executors.newFixedThreadPool(2);try{
            var inicio=new CountDownLatch(1);var compra=concorrente.submit(()->{inicio.await();try{return s.comprar(corrida,v,amanha,"capuz-linho",4);}catch(ConflitoException e){return null;}});
            var abandono=concorrente.submit(()->{inicio.await();return s.abandonar(corrida,v,amanha,"capuz-linho",4);});inicio.countDown();
            var comprado=compra.get(20,TimeUnit.SECONDS);var cancelado=abandono.get(20,TimeUnit.SECONDS);assertEquals(comprado!=null,cancelado.getRecibo()!=null);
            assertEquals(comprado==null?640:585,dados.carteira(7).getMoedas());assertEquals(comprado==null?4:5,dados.carteira(7).getRevisao());
        }finally{concorrente.shutdownNow();}
        var antes=dados.carteira(7);var repetido=UUID.randomUUID();var dupla=Executors.newFixedThreadPool(2);try{
            var inicio=new CountDownLatch(1);Callable<WilddrawLojaOficialServico.Recibo> worker=()->{inicio.await();return s.comprar(repetido,v,amanha,"gibao-couro",antes.getRevisao());};var a=dupla.submit(worker);var b=dupla.submit(worker);inicio.countDown();var ra=a.get(20,TimeUnit.SECONDS);var rb=b.get(20,TimeUnit.SECONDS);assertEquals(ra.getItem(),rb.getItem());assertNotEquals(ra.isIdempotente(),rb.isIdempotente());
        }finally{dupla.shutdownNow();}
        assertEquals(antes.getMoedas()-100,dados.carteira(7).getMoedas());assertEquals(antes.getRevisao()+1,dados.carteira(7).getRevisao());
        // Fixture exclusivamente QA: conta 9 iniciada mas sem moedas; nunca importa saldo.
        tx.execute(st->{saves.bloquear(9);progresso.iniciar(9,55,instant.get());return null;});var semSaldo=new WilddrawLojaOficialServico(auth(9),saves,dados,progresso,loja,catalogo,tx,clock);
        assertThrows(ConflitoException.class,()->semSaldo.comprar(UUID.randomUUID(),v,amanha,"arco-freixo",0));assertEquals(0,dados.carteira(9).getRevisao());assertEquals(7,progresso.itens(9).size());
        var carteiraAntes=dados.carteira(7);int bolsa=Objects.requireNonNull(jdbc.queryForObject("SELECT count(*)::integer FROM wilddraw_economia_item WHERE id_usuario=7 AND cd_local='BOLSA'",Integer.class));
        for(int i=bolsa;i<120;i++)jdbc.update("INSERT INTO wilddraw_economia_item(id_usuario,cd_item,cd_ficha,cd_origem,cd_local,dh_criacao) VALUES(7,?,'capuz-linho','COMPRA','BOLSA',now())","compra:"+UUID.randomUUID());
        var depo=s.comprar(UUID.randomUUID(),v,amanha,"luvas-costura",carteiraAntes.getRevisao());assertEquals("DEPOSITO",depo.getLocal());
        for(int i=1;i<360;i++)jdbc.update("INSERT INTO wilddraw_economia_item(id_usuario,cd_item,cd_ficha,cd_origem,cd_local,dh_criacao) VALUES(7,?,'capuz-linho','COMPRA','DEPOSITO',now())","compra:"+UUID.randomUUID());
        var cheio=dados.carteira(7);assertFalse(s.cotar().isEspaco());assertThrows(ConflitoException.class,()->s.comprar(UUID.randomUUID(),v,amanha,"manto-viajante",cheio.getRevisao()));assertEquals(cheio,dados.carteira(7));
    }
    private static AutorizacaoService auth(long id){var a=mock(AutorizacaoService.class);var u=new UsuarioAutenticado(id,null,null,null,0,Instant.now());when(a.exigir(Modulo.GAMES,Acao.LEITURA)).thenReturn(u);when(a.exigir(Modulo.GAMES,Acao.ESCRITA)).thenReturn(u);return a;}
}
