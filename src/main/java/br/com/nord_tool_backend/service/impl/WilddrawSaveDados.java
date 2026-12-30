package br.com.nord_tool_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.*;
import java.util.*;

/** Persistence only. Caller locks the single account row within a transaction. */
@Repository
@RequiredArgsConstructor
class WilddrawSaveDados {
    private final NamedParameterJdbcTemplate jdbc;
    Optional<Registro> ler(long usuario){
        return jdbc.query("SELECT * FROM wilddraw_save WHERE id_usuario=:usuario",Map.of("usuario",usuario),
                (rs,n)->registro(rs)).stream().findFirst();
    }

    Registro bloquear(long usuario){
        jdbc.update("INSERT INTO wilddraw_save(id_usuario) VALUES (:usuario) ON CONFLICT DO NOTHING",Map.of("usuario",usuario));
        return jdbc.query("SELECT * FROM wilddraw_save WHERE id_usuario=:usuario FOR UPDATE",Map.of("usuario",usuario),
                (rs,n)->registro(rs)).stream().findFirst().orElseThrow();
    }

    Optional<Operacao> operacao(long usuario,UUID id){
        return jdbc.query("SELECT * FROM wilddraw_save_operacao WHERE id_usuario=:usuario AND id_operacao=:id",
                Map.of("usuario",usuario,"id",id),(rs,n)->new Operacao(rs.getLong("nr_revisao_base"),
                        rs.getLong("nr_revisao_aplicada"),rs.getInt("nr_schema"),rs.getString("cd_sha256"),
                        rs.getLong("nr_epoch"),rs.getObject("id_lease",UUID.class))).stream().findFirst();
    }

    boolean salvar(long usuario,long base,int schema,String snapshot,UUID lease,long epoch,Instant agora){
        return jdbc.update("UPDATE wilddraw_save SET nr_revisao=nr_revisao+1,nr_schema=:schema,"
                        + "js_snapshot=CAST(:snapshot AS jsonb),dh_atualizacao=:agora WHERE id_usuario=:usuario "
                        + "AND nr_revisao=:base AND nr_epoch=:epoch AND id_lease=:lease AND dh_lease_expiracao>:agora",
                Map.of("usuario",usuario,"base",base,"schema",schema,"snapshot",snapshot,"lease",lease,
                        "epoch",epoch,"agora",temporal(agora)))==1;
    }

    void registrarOperacao(long usuario,UUID id,Operacao op,Instant agora){
        jdbc.update("INSERT INTO wilddraw_save_operacao(id_usuario,id_operacao,nr_revisao_base,"
                + "nr_revisao_aplicada,nr_schema,cd_sha256,nr_epoch,id_lease,dh_operacao) "
                + "VALUES (:usuario,:id,:base,:aplicada,:schema,:sha,:epoch,:lease,:agora)",
                Map.of("usuario",usuario,"id",id,"base",op.getBase(),"aplicada",op.getAplicada(),"schema",op.getSchema(),
                        "sha",op.getSha256(),"epoch",op.getEpoch(),"lease",op.getLease(),"agora",temporal(agora)));
    }

    Optional<OperacaoLease> operacaoLease(long usuario,UUID id){
        return jdbc.query("SELECT * FROM wilddraw_save_lease_operacao WHERE id_usuario=:usuario AND id_operacao=:id",
                Map.of("usuario",usuario,"id",id),(rs,n)->new OperacaoLease(rs.getLong("nr_revisao_base"),
                        rs.getBoolean("bl_transferir"),rs.getLong("nr_epoch"),rs.getObject("id_lease",UUID.class))).stream().findFirst();
    }

    boolean tomarLease(long usuario,long epochAnterior,UUID lease,Instant expira){
        return jdbc.update("UPDATE wilddraw_save SET nr_epoch=nr_epoch+1,id_lease=:lease,dh_lease_expiracao=:expira "
                + "WHERE id_usuario=:usuario AND nr_epoch=:anterior",
                Map.of("usuario",usuario,"anterior",epochAnterior,"lease",lease,"expira",temporal(expira)))==1;
    }

    void registrarLease(long usuario,UUID id,OperacaoLease op,Instant agora){
        jdbc.update("INSERT INTO wilddraw_save_lease_operacao(id_usuario,id_operacao,nr_revisao_base,"
                + "bl_transferir,nr_epoch,id_lease,dh_operacao) VALUES (:usuario,:id,:base,:transferir,:epoch,:lease,:agora)",
                Map.of("usuario",usuario,"id",id,"base",op.getBase(),"transferir",op.isTransferir(),
                        "epoch",op.getEpoch(),"lease",op.getLease(),"agora",temporal(agora)));
    }

    boolean renovar(long usuario,UUID lease,long epoch,Instant agora,Instant expira){
        return jdbc.update("UPDATE wilddraw_save SET dh_lease_expiracao=:expira WHERE id_usuario=:usuario "
                + "AND nr_epoch=:epoch AND id_lease=:lease AND dh_lease_expiracao>:agora",
                Map.of("usuario",usuario,"lease",lease,"epoch",epoch,"agora",temporal(agora),"expira",temporal(expira)))==1;
    }

    private static Registro registro(ResultSet rs)throws SQLException{
        return new Registro(rs.getLong("nr_revisao"),rs.getInt("nr_schema"),rs.getString("js_snapshot"),
                instante(rs,"dh_atualizacao"),rs.getLong("nr_epoch"),rs.getObject("id_lease",UUID.class),
                instante(rs,"dh_lease_expiracao"));
    }
    private static Instant instante(ResultSet rs,String col)throws SQLException{
        OffsetDateTime v=rs.getObject(col,OffsetDateTime.class);return v==null?null:v.toInstant();
    }
    private static OffsetDateTime temporal(Instant v){return v.atOffset(ZoneOffset.UTC);}
    @Value static class Registro {
        long revisao;int schema;String snapshot;Instant atualizado;
        long epoch;UUID lease;Instant expira;
        boolean ativa(Instant agora){return expira!=null&&agora.isBefore(expira);}
        boolean vigente(UUID token,long geracao,Instant agora){return ativa(agora)&&epoch==geracao&&Objects.equals(lease,token);}
        static Registro vazio(){return new Registro(0,WilddrawSaveContrato.SCHEMA,null,null,0,null,null);}
    }
    @Value static class Operacao {long base;long aplicada;int schema;String sha256;long epoch;UUID lease;}
    @Value static class OperacaoLease {long base;boolean transferir;long epoch;UUID lease;}
}
