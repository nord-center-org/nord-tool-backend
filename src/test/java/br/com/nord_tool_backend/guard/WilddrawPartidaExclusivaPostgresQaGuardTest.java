package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.repository.WilddrawEventoRepository;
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

@EnabledIfEnvironmentVariable(named="WILDDRAW_ISOLATED_QA",matches="true")
/** Guarda opt-in de fronteira transacional: autoridade, isolamento ou idempotência em PostgreSQL descartável. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawPartidaExclusivaPostgresQaGuardTest {
    private static WilddrawEconomiaDados.Partida campanha(long usuario){
        return new WilddrawEconomiaDados.Partida(UUID.randomUUID(),usuario,UUID.randomUUID(),1L,
                UUID.randomUUID(),"campanha-inicial-v1",1L,2L,"ABERTA",null);
    }
    private static String disputa(CountDownLatch ready,CountDownLatch go,Callable<Boolean> acao)throws Exception{
        ready.countDown();if(!go.await(10,TimeUnit.SECONDS))throw new IllegalStateException("barreira");
        try{return acao.call()?"aceita":"recusada";}
        catch(ConflitoException e){assertEquals("WILDDRAW_PARTIDA_ATIVA",e.getCdErro());return "conflito";}
    }
    private static void conflito(Runnable r){
        assertEquals("WILDDRAW_PARTIDA_ATIVA",assertThrows(ConflitoException.class,r::run).getCdErro());
    }
    @Test void contaTemUnicaPartidaEntreCampanhaMensalSazonalComConcorrencia()throws Exception{
        var ds=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:55476/wilddraw_partida_exclusiva_qa","qa_wilddraw","");
        var jdbc=new JdbcTemplate(ds);
        assertEquals("wilddraw_partida_exclusiva_qa",jdbc.queryForObject("SELECT current_database()",String.class));
        assertTrue(jdbc.queryForObject("SHOW data_directory",String.class).replace('\\','/').endsWith("/nord-work/wd-save-q106-db-20261228/cluster"));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_partida",Long.class));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_evento_tentativa",Long.class));
        var named=new NamedParameterJdbcTemplate(ds);var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
        var eventos=new WilddrawEventoRepository(named);var dados=new WilddrawCompeticaoDados(named);
        var economia=new WilddrawEconomiaDados(named);
        var agora=Instant.parse("2026-12-29T12:00:00Z");
        var mensal=WilddrawCalendario.obter("mensal-2026-12");var festival=WilddrawCalendario.obter("festival-lanternas-2026");
        var r1=tx.execute(st->{eventos.registrarEdicao(mensal.getId(),mensal.getFim(),3);eventos.bloquearEdicao(mensal.getId());return dados.provisionar(WilddrawCompeticaoV2ServiceImpl.regra(mensal,"facil"));});
        var r2=tx.execute(st->{eventos.registrarEdicao(festival.getId(),festival.getFim(),5);eventos.bloquearEdicao(festival.getId());return dados.provisionar(WilddrawCompeticaoV2ServiceImpl.regra(festival,"medio"));});
        var p7=campanha(7);tx.executeWithoutResult(st->economia.inserir(p7,agora));
        conflito(()->tx.execute(st->dados.reservar(r1,7,UUID.randomUUID(),agora)));
        conflito(()->tx.execute(st->eventos.iniciar(festival.getId(),7,WilddrawCompeticaoRegra.diaBrasilia(agora),UUID.randomUUID(),agora)));
        assertTrue(Boolean.TRUE.equals(tx.execute(st->economia.cancelar(p7,agora.plusSeconds(1)))));
        UUID e7=UUID.randomUUID();assertTrue(Boolean.TRUE.equals(tx.execute(st->dados.reservar(r1,7,e7,agora.plusSeconds(2)))));
        conflito(()->tx.execute(st->dados.reservar(r2,7,UUID.randomUUID(),agora.plusSeconds(3))));
        conflito(()->tx.executeWithoutResult(st->economia.inserir(campanha(7),agora.plusSeconds(3))));
        var p8=campanha(8);tx.executeWithoutResult(st->economia.inserir(p8,agora.plusSeconds(3)));
        assertTrue(Boolean.TRUE.equals(tx.execute(st->dados.concluir(e7,7,80,agora.plusSeconds(10)))));
        UUID e7s=UUID.randomUUID();assertTrue(Boolean.TRUE.equals(tx.execute(st->dados.reservar(r2,7,e7s,agora.plusSeconds(11)))));
        // An expired event does not hold the account indefinitely.
        tx.executeWithoutResult(st->economia.inserir(campanha(7),agora.plusSeconds(7212)));
        var executor=Executors.newFixedThreadPool(2);
        try{
            var ready=new CountDownLatch(2);var go=new CountDownLatch(1);
            var f1=executor.submit(()->disputa(ready,go,()->tx.execute(st->{economia.inserir(campanha(9),agora);return true;})));
            var f2=executor.submit(()->disputa(ready,go,()->tx.execute(st->dados.reservar(r1,9,UUID.randomUUID(),agora))));
            assertTrue(ready.await(10,TimeUnit.SECONDS));go.countDown();
            assertEquals(Set.of("aceita","conflito"),Set.of(f1.get(20,TimeUnit.SECONDS),f2.get(20,TimeUnit.SECONDS)));
        }finally{executor.shutdownNow();}
        long abertas=jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_partida WHERE id_usuario=9 AND cd_estado='ABERTA'",Long.class);
        long eventosAtivos=jdbc.queryForObject("SELECT count(*) FROM wilddraw_evento_tentativa WHERE id_usuario=9 AND nr_pontuacao IS NULL",Long.class);
        assertEquals(1L,abertas+eventosAtivos);
    }
}
