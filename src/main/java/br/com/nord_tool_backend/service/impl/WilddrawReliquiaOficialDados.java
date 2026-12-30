package br.com.nord_tool_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import java.time.*;
import java.util.*;

@RequiredArgsConstructor
class WilddrawReliquiaOficialDados {
    private final NamedParameterJdbcTemplate jdbc;
    @Value static class Premio {long regra;String tipo;String id;String nome;String raridade;String edicao;Integer posicao;}
    @Value static class Reliquia {String id;String raridade;}
    private static final String PREMIO="SELECT p.id_regra,p.cd_tipo,p.cd_premio,p.nm_premio,p.cd_raridade,r.cd_edicao,p.nr_posicao FROM wilddraw_competicao_premio p JOIN wilddraw_competicao_regra r USING(id_regra) ";
    private static Premio premio(java.sql.ResultSet r)throws java.sql.SQLException{
        return new Premio(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getString(6),r.getObject(7,Integer.class));
    }
    List<Premio> premios(long u){
        return jdbc.query(PREMIO+"WHERE p.id_usuario=:u ORDER BY r.dh_premiacao DESC,p.nr_posicao NULLS LAST,p.cd_premio",Map.of("u",u),(r,n)->premio(r));
    }
    Optional<Premio> equipada(long u){
        return jdbc.query(PREMIO+"JOIN wilddraw_economia_reliquia_equipada e ON e.id_usuario=p.id_usuario AND e.id_regra=p.id_regra AND e.cd_tipo=p.cd_tipo WHERE p.id_usuario=:u",Map.of("u",u),(r,n)->premio(r)).stream().findFirst();
    }
    boolean equipar(long u,String id,Instant agora){
        return jdbc.update("INSERT INTO wilddraw_economia_reliquia_equipada(id_usuario,id_regra,cd_tipo,dh_equipada) SELECT id_usuario,id_regra,cd_tipo,:agora FROM wilddraw_competicao_premio WHERE id_usuario=:u AND cd_premio=:id ON CONFLICT(id_usuario) DO UPDATE SET id_regra=EXCLUDED.id_regra,cd_tipo=EXCLUDED.cd_tipo,dh_equipada=EXCLUDED.dh_equipada",
                Map.of("u",u,"id",id,"agora",OffsetDateTime.ofInstant(agora,ZoneOffset.UTC)))==1;
    }
    void desequipar(long u){
        jdbc.update("DELETE FROM wilddraw_economia_reliquia_equipada WHERE id_usuario=:u",Map.of("u",u));
    }
    void congelar(long u,UUID id,Premio p){
        if(jdbc.update("INSERT INTO wilddraw_economia_regra_v4(id_partida,id_usuario,id_regra,cd_tipo,cd_premio,cd_raridade) SELECT :id,id_usuario,id_regra,cd_tipo,cd_premio,cd_raridade FROM wilddraw_competicao_premio WHERE id_usuario=:u AND id_regra=:r AND cd_tipo=:tipo",
                Map.of("id",id,"u",u,"r",p.regra,"tipo",p.tipo))!=1)throw new IllegalStateException("Premio congelado inexistente");
    }
    Optional<Reliquia> congelada(long u,UUID id){
        return jdbc.query("SELECT cd_premio,cd_raridade FROM wilddraw_economia_regra_v4 WHERE id_usuario=:u AND id_partida=:id",Map.of("u",u,"id",id),(r,n)->new Reliquia(r.getString(1),r.getString(2))).stream().findFirst();
    }
}
