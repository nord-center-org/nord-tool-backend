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

@EnabledIfEnvironmentVariable(named="WILDDRAW_SALA_RESERVA_QA",matches="true")
/** Guarda opt-in de fronteira transacional: autoridade, isolamento ou idempotência em PostgreSQL descartável. Mantém o pacote Java da implementação para não tornar públicas as fixtures internas. */
class WilddrawSalaReservaPostgresQaGuardTest {
    private static WilddrawEconomiaDados.Partida campanha(long u){
        return new WilddrawEconomiaDados.Partida(UUID.randomUUID(),u,UUID.randomUUID(),1L,UUID.randomUUID(),"campanha-inicial-v1",1L,2L,"ABERTA",null);
    }
    @Test void exclusividadeComCampanhaEventoExpiracaoETransferencia()throws Exception{
        var ds=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:55476/wilddraw_sala_reserva_qa","qa_wilddraw","");
        var jdbc=new JdbcTemplate(ds);
        assertEquals("wilddraw_sala_reserva_qa",jdbc.queryForObject("SELECT current_database()",String.class));
        assertTrue(jdbc.queryForObject("SHOW data_directory",String.class).replace('\\','/').endsWith("/nord-work/wd-save-q106-db-20261228/cluster"));
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM wilddraw_sala_reserva",Long.class));
        var named=new NamedParameterJdbcTemplate(ds);var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
        var sala=new WilddrawSalaReserva(named,tx);var economia=new WilddrawEconomiaDados(named);
        var eventos=new WilddrawEventoRepository(named);var ranking=new WilddrawCompeticaoDados(named);
        var agora=Instant.parse("2026-12-29T12:00:00Z");
        var mensal=WilddrawCalendario.obter("mensal-2026-12");
        var regra=tx.execute(st->{eventos.registrarEdicao(mensal.getId(),mensal.getFim(),3);eventos.bloquearEdicao(mensal.getId());return ranking.provisionar(WilddrawCompeticaoV2ServiceImpl.regra(mensal,"facil"));});
        UUID a=UUID.randomUUID(),b=UUID.randomUUID();
        assertEquals(agora.plus(WilddrawSalaReserva.VALIDADE),sala.reservar(7,a,agora));
        assertEquals(agora.plusSeconds(30).plus(WilddrawSalaReserva.VALIDADE),sala.reservar(7,a,agora.plusSeconds(30)));
        conflito(()->sala.reservar(7,b,agora.plusSeconds(31)));
        conflito(()->tx.executeWithoutResult(st->economia.inserir(campanha(7),agora.plusSeconds(32))));
        conflito(()->tx.execute(st->ranking.reservar(regra,7,UUID.randomUUID(),agora.plusSeconds(33))));
        assertEquals(agora.plus(WilddrawSalaReserva.VALIDADE),sala.reservar(8,b,agora));
        // Uma liberacao velha nunca remove a reserva de uma instancia nova.
        sala.liberar(7,b);
        conflito(()->sala.reservar(7,b,agora.plusSeconds(34)));
        sala.liberar(7,a);
        var p=campanha(7);tx.executeWithoutResult(st->economia.inserir(p,agora.plusSeconds(35)));
        conflito(()->sala.reservar(7,a,agora.plusSeconds(36)));
        assertTrue(Boolean.TRUE.equals(tx.execute(st->economia.cancelar(p,agora.plusSeconds(37)))));
        UUID evento=UUID.randomUUID();assertTrue(Boolean.TRUE.equals(tx.execute(st->ranking.reservar(regra,7,evento,agora.plusSeconds(38)))));
        conflito(()->sala.reservar(7,a,agora.plusSeconds(39)));
        assertTrue(Boolean.TRUE.equals(tx.execute(st->ranking.concluir(evento,7,80,agora.plusSeconds(40)))));
        sala.reservar(7,a,agora.plusSeconds(41));
        sala.reservar(7,b,agora.plusSeconds(300));
        sala.liberar(7,a);
        conflito(()->sala.reservar(7,a,agora.plusSeconds(301)));
        // Uma conexao perdida expira; sem renovacao antiga nao pode reconquistar a conta.
        var p8=campanha(8);tx.executeWithoutResult(st->economia.inserir(p8,agora.plusSeconds(181)));
        conflito(()->sala.reservar(8,b,agora.plusSeconds(182)));
        // Corrida real entre reserva de sala e emissao oficial: exatamente uma vence.
        var pool=Executors.newFixedThreadPool(2);
        try{
            var go=new CountDownLatch(1);
            var fs=pool.submit(()->{go.await();try{sala.reservar(9,a,agora);return true;}catch(ConflitoException e){return false;}});
            var fp=pool.submit(()->{go.await();try{tx.executeWithoutResult(st->economia.inserir(campanha(9),agora));return true;}catch(ConflitoException e){return false;}});
            go.countDown();assertNotEquals(fs.get(20,TimeUnit.SECONDS),fp.get(20,TimeUnit.SECONDS));
        }finally{pool.shutdownNow();}
        long reservas=jdbc.queryForObject("SELECT count(*) FROM wilddraw_sala_reserva WHERE id_usuario=9",Long.class);
        long partidas=jdbc.queryForObject("SELECT count(*) FROM wilddraw_economia_partida WHERE id_usuario=9 AND cd_estado='ABERTA'",Long.class);
        assertEquals(1,reservas+partidas);
    }
    private static void conflito(Runnable r){assertEquals("WILDDRAW_PARTIDA_ATIVA",assertThrows(ConflitoException.class,r::run).getCdErro());}
}
