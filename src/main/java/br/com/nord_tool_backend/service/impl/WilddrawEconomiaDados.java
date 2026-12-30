package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.repository.WilddrawPartidaAtiva;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.*;
import java.util.*;

/** Persistência Q108: uma carteira por usuário, ticket emitido no servidor e recibo imutável.
 * Chamador mantém a ordem de locks save -> ticket -> carteira. */
@Repository
@RequiredArgsConstructor
class WilddrawEconomiaDados {
    private final NamedParameterJdbcTemplate jdbc;
    @Value static class Carteira {long revisao;long moedas;long diamantes;}
    @Value static class Partida {UUID id;long usuario;UUID operacao;long epoch;UUID lease;String versao;long raiz;long sementeCombate;String estado;String hash;}
    @Value static class Recibo {UUID partida;long revisao;int ticks;int moedas;int diamantes;int abates;boolean capituloConcluido;}

    @Value static class Prefixo {long revisao;UUID operacao;long epoch;int ticks;boolean terminalDeclarado;String quadros;}
    Optional<Prefixo> prefixo(long usuario,UUID id){
        return jdbc.query("SELECT nr_revisao,id_operacao,nr_epoch,nr_ticks,bl_terminal_declarado,js_quadros::text FROM wilddraw_economia_prefixo WHERE id_usuario=:usuario AND id_partida=:id",
                Map.of("usuario",usuario,"id",id),(rs,n)->new Prefixo(rs.getLong(1),rs.getObject(2,UUID.class),rs.getLong(3),rs.getInt(4),rs.getBoolean(5),rs.getString(6))).stream().findFirst();
    }
    // Chamador mantém lock save -> ticket. Revisão esperada protege também o CAS em uma aba velha.
    boolean guardarPrefixo(long usuario,UUID id,long base,Prefixo p,Instant agora){
        var params=Map.of("usuario",usuario,"id",id,"revisao",p.getRevisao(),"op",p.getOperacao(),
                "epoch",p.getEpoch(),"ticks",p.getTicks(),"terminal",p.isTerminalDeclarado(),"quadros",p.getQuadros(),"agora",temporal(agora),"base",base);
        if(base==0)return jdbc.update("INSERT INTO wilddraw_economia_prefixo(id_usuario,id_partida,nr_revisao,id_operacao,nr_epoch,nr_ticks,bl_terminal_declarado,js_quadros,dh_atualizacao) VALUES(:usuario,:id,:revisao,:op,:epoch,:ticks,:terminal,CAST(:quadros AS jsonb),:agora) ON CONFLICT DO NOTHING",params)==1;
        return jdbc.update("UPDATE wilddraw_economia_prefixo SET nr_revisao=:revisao,id_operacao=:op,nr_epoch=:epoch,nr_ticks=:ticks,bl_terminal_declarado=:terminal,js_quadros=CAST(:quadros AS jsonb),dh_atualizacao=:agora WHERE id_usuario=:usuario AND id_partida=:id AND nr_revisao=:base",params)==1;
    }
    void removerPrefixo(long usuario,UUID id){
        jdbc.update("DELETE FROM wilddraw_economia_prefixo WHERE id_usuario=:usuario AND id_partida=:id",Map.of("usuario",usuario,"id",id));
    }

    Carteira carteira(long usuario){
        return jdbc.query("SELECT nr_revisao,nr_moedas,nr_diamantes FROM wilddraw_economia_carteira WHERE id_usuario=:usuario",
                Map.of("usuario",usuario),(rs,n)->carteira(rs)).stream().findFirst().orElse(new Carteira(0,0,0));
    }
    Carteira bloquearCarteira(long usuario){
        jdbc.update("INSERT INTO wilddraw_economia_carteira(id_usuario) VALUES (:usuario) ON CONFLICT DO NOTHING",Map.of("usuario",usuario));
        return jdbc.query("SELECT nr_revisao,nr_moedas,nr_diamantes FROM wilddraw_economia_carteira WHERE id_usuario=:usuario FOR UPDATE",
                Map.of("usuario",usuario),(rs,n)->carteira(rs)).stream().findFirst().orElseThrow();
    }
    Optional<Partida> partida(long usuario,UUID id,boolean lock){
        return jdbc.query("SELECT * FROM wilddraw_economia_partida WHERE id_usuario=:usuario AND id_partida=:id"+(lock?" FOR UPDATE":""),
                Map.of("usuario",usuario,"id",id),(rs,n)->partida(rs)).stream().findFirst();
    }
    Optional<Partida> porOperacao(long usuario,UUID op){
        return jdbc.query("SELECT * FROM wilddraw_economia_partida WHERE id_usuario=:usuario AND id_operacao=:op",
                Map.of("usuario",usuario,"op",op),(rs,n)->partida(rs)).stream().findFirst();
    }
    Optional<Partida> aberta(long usuario){
        return jdbc.query("SELECT * FROM wilddraw_economia_partida WHERE id_usuario=:usuario AND cd_estado='ABERTA'",
                Map.of("usuario",usuario),(rs,n)->partida(rs)).stream().findFirst();
    }
    /** Protege contas migradas mesmo durante uma reversao de configuracao.
     * Chamador detem o lock de save, usado tambem por reforcos e emissoes. */
    boolean exigeV3(long usuario){
        var params=Map.of("usuario",usuario,"versao",WilddrawReplayEconomiaV3Client.VERSAO);
        if(Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM wilddraw_economia_partida WHERE id_usuario=:usuario AND (cd_versao=:versao OR cd_versao='campanha-reliquia-v4'))",params,Boolean.class)))return true;
        if(exigeV4(usuario))return true;
        if(Boolean.TRUE.equals(jdbc.queryForObject("SELECT to_regclass('wilddraw_economia_item') IS NOT NULL",Map.of(),Boolean.class))&&Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM wilddraw_economia_item WHERE id_usuario=:usuario AND cd_origem='FORJA' AND cd_item LIKE 'forja-regional:%')",params,Boolean.class)))return true;
        // DDL antigo ainda suportado; nao consultar tabela que nao existe.
        if(!Boolean.TRUE.equals(jdbc.queryForObject("SELECT to_regclass('wilddraw_economia_reforco') IS NOT NULL",Map.of(),Boolean.class)))return false;
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM wilddraw_economia_reforco WHERE id_usuario=:usuario)",params,Boolean.class));
    }
    boolean exigeV4(long usuario){
        if(!Boolean.TRUE.equals(jdbc.queryForObject("SELECT to_regclass('wilddraw_economia_reliquia_equipada') IS NOT NULL",Map.of(),Boolean.class)))return false;
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM wilddraw_economia_reliquia_equipada WHERE id_usuario=:u)",Map.of("u",usuario),Boolean.class));
    }
    void inserir(Partida p,Instant agora){
        WilddrawPartidaAtiva.reservar(()->jdbc.update("INSERT INTO wilddraw_economia_partida(id_partida,id_usuario,id_operacao,nr_epoch,id_lease,cd_versao,"
                        +"nr_raiz,nr_semente_combate,dh_criacao) VALUES(:id,:usuario,:op,:epoch,:lease,:versao,:raiz,:combate,:agora)",
                Map.of("id",p.getId(),"usuario",p.getUsuario(),"op",p.getOperacao(),"epoch",p.getEpoch(),"lease",p.getLease(),
                        "versao",p.getVersao(),"raiz",p.getRaiz(),"combate",p.getSementeCombate(),"agora",temporal(agora))));
    }
    boolean transferir(Partida anterior,UUID lease,long epoch){
        return jdbc.update("UPDATE wilddraw_economia_partida SET id_lease=:lease,nr_epoch=:epoch "
                        +"WHERE id_usuario=:usuario AND id_partida=:id AND cd_estado='ABERTA' AND nr_epoch=:anterior AND id_lease=:antiga",
                Map.of("usuario",anterior.getUsuario(),"id",anterior.getId(),"lease",lease,"epoch",epoch,
                        "anterior",anterior.getEpoch(),"antiga",anterior.getLease()))==1;
    }
    boolean cancelar(Partida p,Instant agora){
        return jdbc.update("UPDATE wilddraw_economia_partida SET cd_estado='CANCELADA',dh_fim=:agora "
                        +"WHERE id_usuario=:usuario AND id_partida=:id AND cd_estado='ABERTA' AND nr_epoch=:epoch AND id_lease=:lease",
                Map.of("usuario",p.getUsuario(),"id",p.getId(),"epoch",p.getEpoch(),"lease",p.getLease(),"agora",temporal(agora)))==1;
    }
    Optional<Recibo> recibo(long usuario,UUID id){
        return jdbc.query("SELECT * FROM wilddraw_economia_recibo WHERE id_usuario=:usuario AND id_partida=:id",
                Map.of("usuario",usuario,"id",id),(rs,n)->new Recibo(rs.getObject("id_partida",UUID.class),rs.getLong("nr_revisao"),
                        rs.getInt("nr_ticks"),rs.getInt("nr_moedas"),rs.getInt("nr_diamantes"),rs.getInt("nr_abates"),rs.getBoolean("bl_capitulo_concluido"))).stream().findFirst();
    }
    boolean atualizarCarteira(long usuario,long base,Carteira nova){
        return jdbc.update("UPDATE wilddraw_economia_carteira SET nr_revisao=:revisao,nr_moedas=:moedas,nr_diamantes=:diamantes "
                        +"WHERE id_usuario=:usuario AND nr_revisao=:base",
                Map.of("usuario",usuario,"base",base,"revisao",nova.getRevisao(),"moedas",nova.getMoedas(),"diamantes",nova.getDiamantes()))==1;
    }
    boolean finalizar(long usuario,UUID id,String hash,Instant agora){
        return jdbc.update("UPDATE wilddraw_economia_partida SET cd_estado='LIQUIDADA',cd_hash_replay=:hash,dh_fim=:agora "
                        +"WHERE id_usuario=:usuario AND id_partida=:id AND cd_estado='ABERTA'",
                Map.of("usuario",usuario,"id",id,"hash",hash,"agora",temporal(agora)))==1;
    }
    void inserirRecibo(long usuario,Recibo r,Instant agora){
        jdbc.update("INSERT INTO wilddraw_economia_recibo(id_partida,id_usuario,nr_revisao,nr_ticks,nr_moedas,nr_diamantes,"
                        +"nr_abates,bl_capitulo_concluido,dh_liquidacao) VALUES(:id,:usuario,:revisao,:ticks,:moedas,:diamantes,:abates,:concluido,:agora)",
                Map.of("id",r.getPartida(),"usuario",usuario,"revisao",r.getRevisao(),"ticks",r.getTicks(),"moedas",r.getMoedas(),
                        "diamantes",r.getDiamantes(),"abates",r.getAbates(),"concluido",r.isCapituloConcluido(),"agora",temporal(agora)));
    }
    private static Carteira carteira(ResultSet r)throws SQLException{return new Carteira(r.getLong("nr_revisao"),r.getLong("nr_moedas"),r.getLong("nr_diamantes"));}
    private static Partida partida(ResultSet r)throws SQLException{return new Partida(r.getObject("id_partida",UUID.class),r.getLong("id_usuario"),
            r.getObject("id_operacao",UUID.class),r.getLong("nr_epoch"),r.getObject("id_lease",UUID.class),r.getString("cd_versao"),
            r.getLong("nr_raiz"),r.getLong("nr_semente_combate"),r.getString("cd_estado"),r.getString("cd_hash_replay"));}
    private static OffsetDateTime temporal(Instant v){return v.atOffset(ZoneOffset.UTC);}
}
