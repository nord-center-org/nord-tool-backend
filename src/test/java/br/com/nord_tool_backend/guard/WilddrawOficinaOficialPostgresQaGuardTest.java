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

@EnabledIfEnvironmentVariable(named="WILDDRAW_OFICINA_QA",matches="true")
/** Guarda opt-in de fronteira transacional: autoridade, isolamento ou idempotência em PostgreSQL descartável. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawOficinaOficialPostgresQaGuardTest {
    @Test void materiaisReceitaFenceECarteiraCompartilhada()throws Exception{
        var ds=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:55476/wilddraw_oficina_qa","qa_wilddraw","");var jdbc=new JdbcTemplate(ds);
        assertEquals("wilddraw_oficina_qa",jdbc.queryForObject("SELECT current_database()",String.class));
        assertTrue(jdbc.queryForObject("SHOW data_directory",String.class).replace('\\','/').endsWith("/nord-work/wd-save-q106-db-20261228/cluster"));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_campanha",Long.class));
        var named=new NamedParameterJdbcTemplate(ds);var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));var json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
        var saves=new WilddrawSaveDados(named);var dados=new WilddrawEconomiaDados(named);var progresso=new WilddrawEconomiaProgressaoDados(named,json);var loja=new WilddrawLojaOficialDados(named);var oficina=new WilddrawOficinaOficialDados(named);
        var instant=new AtomicReference<>(Instant.parse("2026-12-29T02:59:00Z"));var clock=new Clock(){public ZoneId getZone(){return ZoneOffset.UTC;}public Clock withZone(ZoneId z){return Clock.fixed(instant(),z);}public Instant instant(){return instant.get();}};
        var catalogo=new WilddrawCatalogoEconomiaV2(json,"scripts/wilddraw-catalogo-economia-v2.json");
        var s=new WilddrawOficinaOficialServico(auth(7),saves,dados,progresso,loja,oficina,catalogo,tx,clock);var outro=new WilddrawOficinaOficialServico(auth(8),saves,dados,progresso,loja,oficina,catalogo,tx,clock);
        var vendedor=new WilddrawLojaOficialServico(auth(7),saves,dados,progresso,loja,catalogo,tx,clock);
        var d=LocalDate.parse("2026-12-28");var v=WilddrawOficinaOficialServico.VERSAO;
        assertFalse(s.cotar().isLiberada());assertEquals(2,s.cotar().getMateriais().size());
        tx.execute(st->{saves.bloquear(7);progresso.iniciar(7,99,instant.get());dados.bloquearCarteira(7);assertTrue(dados.atualizarCarteira(7,0,new WilddrawEconomiaDados.Carteira(0,1000,7)));return null;});
        assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,d,"FORJAR","arco-freixo",0));
        assertThrows(EntradaInvalidaException.class,()->s.executar(UUID.randomUUID(),v,d,"FORJAR","arco-raiz-antiga",0));
        var op=UUID.randomUUID();var m=s.executar(op,v,d,"COMPRAR","madeira-freixo",0);
        assertEquals(970,m.getMoedas());assertEquals(1,m.getMadeira());assertEquals(7,m.getRestante());assertNull(m.getItem());assertEquals(1,m.getRevisaoCarteira());
        assertTrue(s.executar(op,v,d,"COMPRAR","madeira-freixo",0).isIdempotente());assertNull(outro.consultar(op));
        assertThrows(ConflitoException.class,()->s.executar(op,v,d,"COMPRAR","fio-linho",0));
        assertThrows(ConflitoException.class,()->vendedor.comprar(UUID.randomUUID(),"loja-base-v1",d,"arco-freixo",0));
        var pool=Executors.newFixedThreadPool(2);try{
            var start=new CountDownLatch(1);var mesmo=UUID.randomUUID();
            Callable<WilddrawOficinaOficialServico.Recibo> w=()->{start.await();return s.executar(mesmo,v,d,"COMPRAR","madeira-freixo",1);};
            var a=pool.submit(w);var b=pool.submit(w);start.countDown();assertNotEquals(a.get(20,TimeUnit.SECONDS).isIdempotente(),b.get(20,TimeUnit.SECONDS).isIdempotente());
        }finally{pool.shutdownNow();}
        s.executar(UUID.randomUUID(),v,d,"COMPRAR","fio-linho",2);assertTrue(s.cotar().isPodeForjar());assertEquals(910,dados.carteira(7).getMoedas());
        // Colisao de ID de item: tudo deve voltar, inclusive materiais e revisao.
        var falha=UUID.randomUUID();jdbc.update("INSERT INTO wilddraw_economia_item(id_usuario,cd_item,cd_ficha,cd_origem,cd_local,dh_criacao) VALUES(7,?,'arco-freixo','FORJA','BOLSA',now())","forja:"+falha);
        assertThrows(DuplicateKeyException.class,()->s.executar(falha,v,d,"FORJAR","arco-freixo",3));assertEquals(3,dados.carteira(7).getRevisao());assertTrue(s.cotar().isPodeForjar());assertNull(s.consultar(falha));
        var forja=UUID.randomUUID();var f=s.executar(forja,v,d,"FORJAR","arco-freixo",3);
        assertEquals(0,f.getMadeira());assertEquals(0,f.getLinho());assertEquals(0,f.getPreco());assertEquals(910,f.getMoedas());assertEquals(4,f.getRevisaoCarteira());assertEquals("forja:"+forja,f.getItem());assertEquals("FORJA",progresso.item(7,f.getItem()).orElseThrow().getOrigem());assertFalse(s.cotar().isPodeForjar());
        assertTrue(s.abandonar(forja,v,d,"FORJAR","arco-freixo",3).isIdempotente());assertEquals(f.getItem(),s.consultar(forja).getItem());
        assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,d,"FORJAR","arco-freixo",4));
        var abandonado=UUID.randomUUID();assertTrue(s.abandonar(abandonado,v,d,"COMPRAR","fio-linho",4).isAbandonada());assertThrows(ConflitoException.class,()->s.executar(abandonado,v,d,"COMPRAR","fio-linho",4));
        assertTrue(s.abandonar(abandonado,v,d,"COMPRAR","fio-linho",4).isIdempotente());assertNull(s.consultar(abandonado).getRevisaoCarteira());
        // Guerra de revisao compartilhada: apenas uma compra de loja ou oficina pode vencer.
        var corrida=Executors.newFixedThreadPool(2);try{
            var start=new CountDownLatch(1);
            var a=corrida.submit(()->{start.await();try{s.executar(UUID.randomUUID(),v,d,"COMPRAR","fio-linho",4);return true;}catch(ConflitoException e){return false;}});
            var b=corrida.submit(()->{start.await();try{vendedor.comprar(UUID.randomUUID(),"loja-base-v1",d,"capuz-linho",4);return true;}catch(ConflitoException e){return false;}});
            start.countDown();assertNotEquals(a.get(20,TimeUnit.SECONDS),b.get(20,TimeUnit.SECONDS));
        }finally{corrida.shutdownNow();}
        assertEquals(5,dados.carteira(7).getRevisao());
        for(int i=2;i<8;i++)s.executar(UUID.randomUUID(),v,d,"COMPRAR","madeira-freixo",dados.carteira(7).getRevisao());
        long rev=dados.carteira(7).getRevisao();assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,d,"COMPRAR","madeira-freixo",rev));
        instant.set(Instant.parse("2026-12-29T03:00:00Z"));var amanha=d.plusDays(1);
        assertEquals(8,s.cotar().getMateriais().get(0).getRestante());assertThrows(ConflitoException.class,()->s.executar(UUID.randomUUID(),v,d,"COMPRAR","madeira-freixo",rev));
        assertEquals(7,s.executar(UUID.randomUUID(),v,amanha,"COMPRAR","madeira-freixo",rev).getRestante());
        assertTrue(s.executar(op,v,d,"COMPRAR","madeira-freixo",0).isIdempotente());assertFalse(outro.cotar().isLiberada());assertNull(outro.consultar(forja));
    }
    private static AutorizacaoService auth(long id){var a=mock(AutorizacaoService.class);var u=new UsuarioAutenticado(id,null,null,null,0,Instant.now());when(a.exigir(Modulo.GAMES,Acao.LEITURA)).thenReturn(u);when(a.exigir(Modulo.GAMES,Acao.ESCRITA)).thenReturn(u);return a;}
}
