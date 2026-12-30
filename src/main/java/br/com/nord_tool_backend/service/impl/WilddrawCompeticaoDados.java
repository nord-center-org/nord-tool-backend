package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.repository.WilddrawPartidaAtiva;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.*;
import java.util.*;

/**
 * V2 persistence. Never invoked by the legacy controller.
 * Callers must lock the shared edition row inside the same transaction before
 * starting/resuming a reservation or closing an edition. Scores are server replay
 * outputs only. No endpoint must accept these methods' numerical result directly.
 */
@Repository
@RequiredArgsConstructor
class WilddrawCompeticaoDados {
    private static final String REGRA =
        "SELECT r.*, e.dh_fim FROM wilddraw_competicao_regra r JOIN wilddraw_evento e USING(cd_edicao) ";
    private static final String RESERVA =
        "SELECT t.id_tentativa,t.id_usuario,t.dh_inicio,t.dh_expiracao,t.nr_pontuacao,r.*,e.dh_fim "
        + "FROM wilddraw_evento_tentativa t JOIN wilddraw_competicao_regra r USING(id_regra,cd_edicao) "
        + "JOIN wilddraw_evento e USING(cd_edicao) ";
    private static final String MELHORES =
        "WITH melhores AS (SELECT DISTINCT ON(id_usuario) id_usuario,nr_pontuacao,dh_conclusao "
        + "FROM wilddraw_evento_tentativa WHERE id_regra=:regra AND nr_pontuacao IS NOT NULL "
        + "ORDER BY id_usuario,nr_pontuacao DESC,dh_conclusao ASC) ";
    private final NamedParameterJdbcTemplate jdbc;

    Optional<RegraRegistrada> regra(String particao) {
        return jdbc.query(REGRA + "WHERE r.cd_particao=:particao", Map.of("particao",particao),
                (rs,n)->regra(rs)).stream().findFirst();
    }

    Optional<RegraRegistrada> bloquearRegra(long idRegra) {
        return jdbc.query(REGRA + "WHERE r.id_regra=:regra FOR UPDATE OF r",Map.of("regra",idRegra),
                (rs,n)->regra(rs)).stream().findFirst();
    }

    // Explicit provisioning only: no rules can be supplied by players.
    RegraRegistrada provisionar(WilddrawCompeticaoRegra r) {
        var params = new MapSqlParameterSource()
                .addValue("edicao",r.getEdicao()).addValue("particao",r.particao())
                .addValue("modo",r.getModo()).addValue("dificuldade",r.getDificuldade())
                .addValue("versaoRegra",r.getVersaoRegra()).addValue("versaoMotor",r.getVersaoMotor())
                .addValue("bioma",r.getBioma()).addValue("semente",r.getSemente())
                .addValue("limite",r.getLimite(),java.sql.Types.INTEGER).addValue("perfil",r.getPerfil())
                .addValue("sha",r.getSha256Motor()).addValue("minimo",r.getMinimoParticipacao());
        jdbc.update("INSERT INTO wilddraw_competicao_regra "
                + "(cd_edicao,cd_particao,cd_modo,cd_dificuldade,cd_versao_regra,cd_versao_motor,"
                + "cd_bioma,nr_semente,nr_limite,cd_perfil,cd_sha256_motor,nr_minimo_participacao) "
                + "VALUES (:edicao,:particao,:modo,:dificuldade,:versaoRegra,:versaoMotor,:bioma,:semente,"
                + ":limite,:perfil,:sha,:minimo) ON CONFLICT (cd_particao) DO NOTHING",params);
        RegraRegistrada criada=regra(r.particao()).orElseThrow();
        // Same version cannot silently change the bundle, reward threshold or closing date.
        if(!criada.getRegra().equals(r)) throw new IllegalStateException("Regra imutavel divergente");
        return criada;
    }

    List<RegraRegistrada> regrasDaEdicao(String edicao){
        return jdbc.query(REGRA+"WHERE r.cd_edicao=:edicao ORDER BY r.cd_modo,r.cd_dificuldade,r.cd_particao",Map.of("edicao",edicao),(rs,n)->regra(rs));
    }
    List<String> pendentes(Instant agora){
        return jdbc.queryForList("SELECT r.cd_particao FROM wilddraw_competicao_regra r JOIN wilddraw_evento e USING(cd_edicao) WHERE r.dh_premiacao IS NULL AND e.dh_fim<=:agora ORDER BY e.dh_fim,r.id_regra LIMIT 30",Map.of("agora",temporal(agora)),String.class);
    }
    @Value static class PremioVisao {String particao;String edicao;String tipo;Integer posicao;String id;String nome;String raridade;}
    List<PremioVisao> premios(long u){
        return jdbc.query("SELECT r.cd_particao,r.cd_edicao,p.cd_tipo,p.nr_posicao,p.cd_premio,p.nm_premio,p.cd_raridade FROM wilddraw_competicao_premio p JOIN wilddraw_competicao_regra r USING(id_regra) WHERE p.id_usuario=:u ORDER BY r.id_regra DESC,p.cd_tipo",
            Map.of("u",u),(rs,n)->new PremioVisao(rs.getString(1),rs.getString(2),rs.getString(3),rs.getObject(4,Integer.class),rs.getString(5),rs.getString(6),rs.getString(7)));
    }
    @Value static class Prefixo {UUID operacao;long revisao;int ticks;boolean terminal;String quadros;}
    Optional<Prefixo> prefixo(UUID id,long u){
        return jdbc.query("SELECT id_operacao,nr_revisao,nr_ticks,bl_terminal,js_quadros::text FROM wilddraw_competicao_prefixo WHERE id_tentativa=:id AND id_usuario=:u",Map.of("id",id,"u",u),(r,n)->new Prefixo(r.getObject(1,UUID.class),r.getLong(2),r.getInt(3),r.getBoolean(4),r.getString(5))).stream().findFirst();
    }
    boolean guardarPrefixo(UUID id,long u,Prefixo p,long base,Instant agora){
        var a=Map.of("id",id,"u",u,"op",p.getOperacao(),"rev",p.getRevisao(),"ticks",p.getTicks(),"terminal",p.isTerminal(),"quadros",p.getQuadros(),"base",base,"agora",temporal(agora));
        if(base==0)return jdbc.update("INSERT INTO wilddraw_competicao_prefixo(id_tentativa,id_usuario,id_operacao,nr_revisao,nr_ticks,bl_terminal,js_quadros,dh_atualizacao) VALUES(:id,:u,:op,:rev,:ticks,:terminal,CAST(:quadros AS jsonb),:agora) ON CONFLICT DO NOTHING",a)==1;
        return jdbc.update("UPDATE wilddraw_competicao_prefixo SET id_operacao=:op,nr_revisao=:rev,nr_ticks=:ticks,bl_terminal=:terminal,js_quadros=CAST(:quadros AS jsonb),dh_atualizacao=:agora WHERE id_tentativa=:id AND id_usuario=:u AND nr_revisao=:base",a)==1;
    }
    Optional<WilddrawCompeticaoRegra.Reserva> ativa(String edicao,long usuario,Instant agora) {
        return jdbc.query(RESERVA + "WHERE t.cd_edicao=:edicao AND t.id_usuario=:usuario "
                + "AND t.nr_pontuacao IS NULL AND t.dh_inicio<=:agora AND t.dh_expiracao>:agora "
                + "AND e.dh_fim>:agora ORDER BY t.dh_inicio DESC LIMIT 1",
                Map.of("edicao",edicao,"usuario",usuario,"agora",temporal(agora)),
                (rs,n)->reserva(rs)).stream().findFirst();
    }

    Optional<WilddrawCompeticaoRegra.Reserva> ultimaHoje(String edicao,long u,LocalDate dia){
        return jdbc.query(RESERVA+"WHERE t.cd_edicao=:edicao AND t.id_usuario=:u AND t.dt_jogo=:dia ORDER BY t.dh_inicio DESC LIMIT 1",Map.of("edicao",edicao,"u",u,"dia",dia),(rs,n)->reserva(rs)).stream().findFirst();
    }
    Optional<WilddrawCompeticaoRegra.Reserva> tentativa(UUID id,long usuario) {
        return jdbc.query(RESERVA + "WHERE t.id_tentativa=:id AND t.id_usuario=:usuario",
                Map.of("id",id,"usuario",usuario),(rs,n)->reserva(rs)).stream().findFirst();
    }

    boolean reservar(RegraRegistrada r,long usuario, UUID id, Instant agora) {
        var regra=r.getRegra();
        return WilddrawPartidaAtiva.reservar(()->jdbc.update("INSERT INTO wilddraw_evento_tentativa "
                + "(id_tentativa,cd_edicao,id_usuario,dt_jogo,dh_inicio,id_regra,dh_expiracao) "
                + "SELECT :id,:edicao,:usuario,:dia,:inicio,:regra,:expiracao "
                + "WHERE NOT EXISTS (SELECT 1 FROM wilddraw_evento_tentativa "
                + "WHERE cd_edicao=:edicao AND id_usuario=:usuario AND nr_pontuacao IS NULL "
                + "AND ((id_regra IS NOT NULL AND dh_expiracao>:inicio) " +
                "OR (id_regra IS NULL AND dh_inicio>:inicio - INTERVAL '2 hours'))) "
                + "ON CONFLICT (cd_edicao,id_usuario,dt_jogo) DO NOTHING",
                Map.of("id",id,"edicao",regra.getEdicao(),"usuario",usuario,
                        "dia",WilddrawCompeticaoRegra.diaBrasilia(agora),"inicio",temporal(agora),
                        "regra",r.getId(),"expiracao",temporal(regra.expiraEm(agora))))==1);
    }

    boolean concluir(UUID id,long usuario,int pontosVerificados,Instant agora) {
        if(pontosVerificados<0) throw new IllegalArgumentException("Resultado invalido");
        return jdbc.update("UPDATE wilddraw_evento_tentativa t SET nr_pontuacao=:pontos,dh_conclusao=:agora "
                + "WHERE t.id_tentativa=:id AND t.id_usuario=:usuario AND t.id_regra IS NOT NULL "
                + "AND t.nr_pontuacao IS NULL AND t.dh_inicio<=:agora AND t.dh_expiracao>:agora "
                + "AND EXISTS (SELECT 1 FROM wilddraw_competicao_regra r JOIN wilddraw_evento e USING(cd_edicao) "
                + "WHERE r.id_regra=t.id_regra AND r.dh_premiacao IS NULL AND e.dh_fim>:agora)",
                Map.of("id",id,"usuario",usuario,"pontos",pontosVerificados,"agora",temporal(agora)))==1;
    }

    List<Classificado> ranking(long idRegra,int limite) {
        if(limite<1||limite>100) throw new IllegalArgumentException("Limite invalido");
        return jdbc.query(MELHORES + "SELECT m.id_usuario,split_part(trim(u.nm_nome),' ',1) AS nome,m.nr_pontuacao "
                + "FROM melhores m JOIN usuario u USING(id_usuario) "
                + "ORDER BY m.nr_pontuacao DESC,m.dh_conclusao ASC,m.id_usuario ASC LIMIT :limite",
                Map.of("regra",idRegra,"limite",limite),
                (rs,n)->new Classificado(rs.getLong("id_usuario"),rs.getString("nome"),rs.getInt("nr_pontuacao")));
    }

    /** Server-provisioned participation item; SQL restricts awards to verified best scores. */
    void premiarParticipacao(RegraRegistrada r,String item,String nome,String raridade) {
        jdbc.update(MELHORES + "INSERT INTO wilddraw_competicao_premio "
                + "(id_regra,id_usuario,cd_tipo,cd_premio,nm_premio,cd_raridade) "
                + "SELECT :regra,id_usuario,'participacao',:item,:nome,:raridade FROM melhores "
                + "WHERE nr_pontuacao>=:minimo ON CONFLICT DO NOTHING",
                Map.of("regra",r.getId(),"item",item,"nome",nome,"raridade",raridade,
                        "minimo",r.getRegra().getMinimoParticipacao()));
    }

    /** Must run after locking a closed rule, using only the server's ranking above. */
    void premiarRanking(RegraRegistrada r,long usuario,int posicao,String item,String nome,String raridade) {
        if(posicao<1||posicao>r.getRegra().topRanking()) throw new IllegalArgumentException("Posicao invalida");
        jdbc.update("INSERT INTO wilddraw_competicao_premio "
                + "(id_regra,id_usuario,cd_tipo,nr_posicao,cd_premio,nm_premio,cd_raridade) "
                + "VALUES (:regra,:usuario,'ranking',:posicao,:item,:nome,:raridade) ON CONFLICT DO NOTHING",
                Map.of("regra",r.getId(),"usuario",usuario,"posicao",posicao,"item",item,"nome",nome,"raridade",raridade));
    }

    boolean registrarPremiacao(long idRegra,Instant agora) {
        return jdbc.update("UPDATE wilddraw_competicao_regra r SET dh_premiacao=:agora "
                + "WHERE r.id_regra=:regra AND r.dh_premiacao IS NULL "
                + "AND EXISTS (SELECT 1 FROM wilddraw_evento e WHERE e.cd_edicao=r.cd_edicao AND e.dh_fim<=:agora)",
                Map.of("regra",idRegra,"agora",temporal(agora)))==1;
    }

    private static RegraRegistrada regra(ResultSet rs) throws SQLException {
        var r=new WilddrawCompeticaoRegra(rs.getString("cd_edicao"),rs.getString("cd_modo"),
                rs.getString("cd_dificuldade"),rs.getString("cd_versao_regra"),rs.getString("cd_versao_motor"),
                rs.getString("cd_bioma"),rs.getLong("nr_semente"),rs.getObject("nr_limite",Integer.class),
                rs.getString("cd_sha256_motor"),rs.getInt("nr_minimo_participacao"),instante(rs,"dh_fim"));
        if(!r.particao().equals(rs.getString("cd_particao")) || !r.getPerfil().equals(rs.getString("cd_perfil")))
            throw new SQLException("Particao competitiva inconsistente");
        return new RegraRegistrada(rs.getLong("id_regra"),r,rs.getObject("dh_premiacao")!=null);
    }

    private static WilddrawCompeticaoRegra.Reserva reserva(ResultSet rs) throws SQLException {
        return new WilddrawCompeticaoRegra.Reserva(rs.getObject("id_tentativa",UUID.class),
                rs.getLong("id_usuario"),regra(rs).getRegra(),instante(rs,"dh_inicio"),
                instante(rs,"dh_expiracao"),rs.getObject("nr_pontuacao",Integer.class));
    }

    private static Instant instante(ResultSet rs,String col) throws SQLException {
        return rs.getObject(col,OffsetDateTime.class).toInstant();
    }
    private static OffsetDateTime temporal(Instant instante) { return instante.atOffset(ZoneOffset.UTC); }
    @Value static class RegraRegistrada { long id; WilddrawCompeticaoRegra regra; boolean premiada; }
    @Value static class Classificado { long usuario; String nome; int pontos; }
}
