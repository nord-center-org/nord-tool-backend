package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.ConflitoException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.*;

/** Rascunho: reserva curta sem carteira/save, no mesmo mutex dos tickets oficiais.
 * A instancia e o UUID do servidor; o codigo visivel pode voltar a ser usado.
 * Nao muda salas de outros jogos nem permite importar saldo offline. */
@Service
@ConditionalOnProperty(name={"wilddraw.save.habilitado","wilddraw.economia.habilitada","wilddraw.progressao.habilitada","wilddraw.sala-reserva.habilitada"},havingValue="true")
class WilddrawSalaReserva {
    static final Duration VALIDADE=Duration.ofMinutes(3);
    static final Duration RENOVAR=Duration.ofSeconds(45);
    private final NamedParameterJdbcTemplate jdbc;
    private final TransactionTemplate tx;
    WilddrawSalaReserva(NamedParameterJdbcTemplate jdbc,TransactionTemplate tx){this.jdbc=jdbc;this.tx=tx;}

    Instant reservar(long usuario,UUID instancia,Instant agora){
        return tx.execute(st->{
            bloquear(usuario);
            var p=Map.of("u",usuario,"i",instancia,"a",agora.atOffset(ZoneOffset.UTC),"e",agora.plus(VALIDADE).atOffset(ZoneOffset.UTC));
            boolean ticket=Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM wilddraw_economia_partida WHERE id_usuario=:u AND cd_estado='ABERTA') OR EXISTS(SELECT 1 FROM wilddraw_evento_tentativa t JOIN wilddraw_evento e USING(cd_edicao) WHERE t.id_usuario=:u AND t.nr_pontuacao IS NULL AND e.dh_fim>:a AND COALESCE(t.dh_expiracao,t.dh_inicio+INTERVAL '2 hours')>:a)",p,Boolean.class));
            if(ticket)throw conflito();
            int n=jdbc.update("INSERT INTO wilddraw_sala_reserva(id_usuario,id_instancia,dh_expira) VALUES(:u,:i,:e) ON CONFLICT(id_usuario) DO UPDATE SET id_instancia=EXCLUDED.id_instancia,dh_expira=EXCLUDED.dh_expira WHERE wilddraw_sala_reserva.id_instancia=:i OR wilddraw_sala_reserva.dh_expira<=:a",p);
            if(n!=1)throw conflito();
            return agora.plus(VALIDADE);
        });
    }
    void liberar(long usuario,UUID instancia){
        tx.execute(st->{bloquear(usuario);jdbc.update("DELETE FROM wilddraw_sala_reserva WHERE id_usuario=:u AND id_instancia=:i",Map.of("u",usuario,"i",instancia));return null;});
    }
    private void bloquear(long usuario){
        jdbc.update("INSERT INTO wilddraw_partida_mutex(id_usuario) VALUES(:u) ON CONFLICT DO NOTHING",Map.of("u",usuario));
        jdbc.queryForObject("SELECT id_usuario FROM wilddraw_partida_mutex WHERE id_usuario=:u FOR UPDATE",Map.of("u",usuario),Long.class);
    }
    private static ConflitoException conflito(){return new ConflitoException("WILDDRAW_PARTIDA_ATIVA","Esta conta ja tem uma partida Wilddraw ativa. Retome-a ou encerre-a antes de abrir outra.");}
}
