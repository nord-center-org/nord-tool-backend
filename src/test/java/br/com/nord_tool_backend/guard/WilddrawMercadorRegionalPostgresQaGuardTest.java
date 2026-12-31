package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.wilddraw.WilddrawMercadorRegionalCatalogo;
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
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="WILDDRAW_MERCADORES_QA",matches="true")
/** Guarda opt-in de fronteira transacional: autoridade, isolamento ou idempotência em PostgreSQL descartável. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawMercadorRegionalPostgresQaGuardTest {
    @Test void provaCapituloPrecoRotacaoEstoqueReciboEIsolamento()throws Exception{
        var ds=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:55476/wilddraw_mercadores_qa","qa_wilddraw","");var jdbc=new JdbcTemplate(ds);
        assertEquals("wilddraw_mercadores_qa",jdbc.queryForObject("SELECT current_database()",String.class));
        assertTrue(jdbc.queryForObject("SHOW data_directory",String.class).replace('\\','/').endsWith("/nord-work/wd-save-q106-db-20261228/cluster"));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_campanha",Long.class));
        var named=new NamedParameterJdbcTemplate(ds);var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));var json=tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
        var saves=new WilddrawSaveDados(named);var dados=new WilddrawEconomiaDados(named);var progresso=new WilddrawEconomiaProgressaoDados(named,json);var loja=new WilddrawLojaOficialDados(named);
        var produto="manto-espinheiro";var d=LocalDate.parse("2026-12-28");while(!WilddrawMercadorRegionalCatalogo.ativa(produto,d))d=d.plusDays(1);
        final LocalDate dia=d;
        var instant=new AtomicReference<>(dia.atTime(12,0).toInstant(ZoneOffset.UTC));var clock=new Clock(){public ZoneId getZone(){return ZoneOffset.UTC;}public Clock withZone(ZoneId z){return Clock.fixed(instant(),z);}public Instant instant(){return instant.get();}};
        var catalogo=new WilddrawCatalogoEconomiaV2(json,"scripts/wilddraw-catalogo-economia-v2.json");
        var s=new WilddrawLojaOficialServico(auth(7),saves,dados,progresso,loja,catalogo,tx,clock,true);var outro=new WilddrawLojaOficialServico(auth(8),saves,dados,progresso,loja,catalogo,tx,clock,true);
        var antigo=new WilddrawLojaOficialServico(auth(7),saves,dados,progresso,loja,catalogo,tx,clock);
        var v=WilddrawMercadorRegionalCatalogo.VERSAO;
        tx.execute(st->{saves.bloquear(7);progresso.iniciar(7,99,instant.get());dados.bloquearCarteira(7);assertTrue(dados.atualizarCarteira(7,0,new WilddrawEconomiaDados.Carteira(0,1000,7)));return null;});
        assertThrows(EntradaInvalidaException.class,antigo::cotarRegionais);
        assertThrows(EntradaInvalidaException.class,()->antigo.comprar(UUID.randomUUID(),v,dia,produto,0));
        assertEquals(20,s.cotarRegionais().getOfertas().size());assertFalse(s.cotarRegionais().getOfertas().get(0).isLiberada());
        assertThrows(ConflitoException.class,()->s.comprar(UUID.randomUUID(),v,dia,produto,0));
        assertThrows(EntradaInvalidaException.class,()->s.comprar(UUID.randomUUID(),v,dia,"arco-raiz-antiga",0));
        // Fixture explicita de conclusao no banco QA, sem confiar em progresso recebido do cliente.
        tx.execute(st->{saves.bloquear(7);var c=progresso.campanha(7,true).orElseThrow();var cap=progresso.capitulo(7,1).orElseThrow();
            UUID id=UUID.randomUUID();var p=new WilddrawEconomiaDados.Partida(id,7,UUID.randomUUID(),1,UUID.randomUUID(),"campanha-loot-v2",99,102,"ABERTA",null);dados.inserir(p,instant.get());assertTrue(dados.finalizar(7,id,"a".repeat(64),instant.get()));assertTrue(progresso.concluir(7,id,c,cap,10,instant.get()));
            assertTrue(dados.atualizarCarteira(7,0,new WilddrawEconomiaDados.Carteira(1,1000,7)));dados.inserirRecibo(7,new WilddrawEconomiaDados.Recibo(id,1,36000,0,0,20,true),instant.get());return null;});
        var oferta=s.cotarRegionais().getOfertas().get(0);assertTrue(oferta.isLiberada());assertTrue(oferta.isAtiva());assertEquals(1,oferta.getTier());assertEquals(176,oferta.getPreco());
        assertThrows(ConflitoException.class,()->s.comprar(UUID.randomUUID(),v,dia,produto,0));
        var pool=Executors.newFixedThreadPool(2);UUID op=UUID.randomUUID();try{
            var start=new CountDownLatch(1);Callable<WilddrawLojaOficialServico.Recibo> w=()->{start.await();return s.comprar(op,v,dia,produto,1);};var a=pool.submit(w);var b=pool.submit(w);start.countDown();var r=a.get(20,TimeUnit.SECONDS);var rr=b.get(20,TimeUnit.SECONDS);assertEquals(r.getItem(),rr.getItem());assertNotEquals(r.isIdempotente(),rr.isIdempotente());
        }finally{pool.shutdownNow();}
        var r=s.consultar(op);assertEquals(824,r.getMoedas());assertEquals(176,r.getPreco());assertEquals(0,r.getRestante());assertEquals(2,r.getRevisaoCarteira());assertNull(outro.consultar(op));
        assertThrows(ConflitoException.class,()->s.comprar(UUID.randomUUID(),v,dia,produto,2));assertEquals(0,s.cotarRegionais().getOfertas().get(0).getRestante());
        assertEquals(7,s.cotar().getOfertas().size());var base=s.comprar(UUID.randomUUID(),"loja-base-v1",dia,"arco-freixo",2);assertEquals(734,base.getMoedas());assertTrue(s.comprar(op,v,dia,produto,1).isIdempotente());
        var abandonado=UUID.randomUUID();assertNull(s.abandonar(abandonado,v,dia,produto,3).getRecibo());assertThrows(ConflitoException.class,()->s.comprar(abandonado,v,dia,produto,3));
        var fora=dia.plusDays(1);while(WilddrawMercadorRegionalCatalogo.ativa(produto,fora))fora=fora.plusDays(1);
        instant.set(fora.atTime(12,0).toInstant(ZoneOffset.UTC));final var diaFora=fora;
        assertFalse(s.cotarRegionais().getOfertas().get(0).isAtiva());assertThrows(ConflitoException.class,()->s.comprar(UUID.randomUUID(),v,diaFora,produto,3));assertTrue(s.comprar(op,v,dia,produto,1).isIdempotente());
        assertFalse(outro.cotarRegionais().getOfertas().get(0).isLiberada());assertEquals(0,outro.cotarRegionais().getMoedas());
    }
    private static AutorizacaoService auth(long id){var a=mock(AutorizacaoService.class);var u=new UsuarioAutenticado(id,null,null,null,0,Instant.now());when(a.exigir(Modulo.GAMES,Acao.LEITURA)).thenReturn(u);when(a.exigir(Modulo.GAMES,Acao.ESCRITA)).thenReturn(u);return a;}
}
