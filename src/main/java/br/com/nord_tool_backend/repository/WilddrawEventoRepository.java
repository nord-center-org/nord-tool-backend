package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.WilddrawEventoDto.Item;
import br.com.nord_tool_backend.dto.WilddrawEventoDto.Premio;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import java.time.*;
import java.util.*;

@Repository
@RequiredArgsConstructor
public class WilddrawEventoRepository {
    private static final String RANKING =
            "WITH melhores AS (SELECT DISTINCT ON (id_usuario) id_usuario, nr_pontuacao, dh_conclusao "
            + "FROM wilddraw_evento_tentativa WHERE cd_edicao = :edicao AND id_regra IS NULL AND nr_pontuacao IS NOT NULL "
            + "ORDER BY id_usuario, nr_pontuacao DESC, dh_conclusao ASC) "
            + "SELECT u.id_usuario, split_part(trim(u.nm_nome), ' ', 1) AS nome, m.nr_pontuacao "
            + "FROM melhores m JOIN usuario u USING (id_usuario) "
            + "ORDER BY m.nr_pontuacao DESC, m.dh_conclusao ASC, m.id_usuario ASC LIMIT :limite";
    private final NamedParameterJdbcTemplate jdbc;

    public void registrarEdicao(String edicao, Instant fim, int premios) {
        jdbc.update("INSERT INTO wilddraw_evento (cd_edicao, dh_fim, nr_premios) VALUES (:edicao,:fim,:premios) "
                + "ON CONFLICT (cd_edicao) DO NOTHING",
                Map.of("edicao", edicao, "fim", temporal(fim), "premios", premios));
    }

    public Optional<Fechamento> bloquearEdicao(String edicao) {
        return jdbc.query("SELECT dh_fim, nr_premios, dh_premiacao FROM wilddraw_evento WHERE cd_edicao=:edicao FOR UPDATE",
                Map.of("edicao", edicao), (rs, n) -> new Fechamento(
                        rs.getObject("dh_fim", OffsetDateTime.class).toInstant(),
                        rs.getInt("nr_premios"), rs.getObject("dh_premiacao") != null)).stream().findFirst();
    }

    public List<String> pendentes(Instant agora) {
        return jdbc.queryForList("SELECT cd_edicao FROM wilddraw_evento WHERE dh_fim <= :agora "
                + "AND dh_premiacao IS NULL ORDER BY dh_fim LIMIT 30", Map.of("agora", temporal(agora)), String.class);
    }

    public boolean iniciouHoje(String edicao, long usuario, LocalDate dia) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM wilddraw_evento_tentativa "
                + "WHERE cd_edicao=:edicao AND id_usuario=:usuario AND dt_jogo=:dia)",
                Map.of("edicao", edicao, "usuario", usuario, "dia", dia), Boolean.class));
    }

    public boolean iniciar(String edicao, long usuario, LocalDate dia, UUID id, Instant agora) {
        return WilddrawPartidaAtiva.reservar(()->jdbc.update("INSERT INTO wilddraw_evento_tentativa "
                + "(id_tentativa,cd_edicao,id_usuario,dt_jogo,dh_inicio) "
                + "SELECT :id,:edicao,:usuario,:dia,:agora WHERE NOT EXISTS (SELECT 1 FROM wilddraw_evento_tentativa " +
                "WHERE cd_edicao=:edicao AND id_usuario=:usuario AND id_regra IS NOT NULL " +
                "AND nr_pontuacao IS NULL AND dh_expiracao>:agora) ON CONFLICT (cd_edicao,id_usuario,dt_jogo) DO NOTHING",
                Map.of("id", id, "edicao", edicao, "usuario", usuario, "dia", dia, "agora", temporal(agora))) ==1);
    }

    public Optional<Registro> tentativa(UUID id, long usuario) {
        return jdbc.query("SELECT cd_edicao, dh_inicio, nr_pontuacao FROM wilddraw_evento_tentativa "
                + "WHERE id_tentativa=:id AND id_usuario=:usuario AND id_regra IS NULL", Map.of("id", id, "usuario", usuario),
                (rs,n) -> new Registro(rs.getString("cd_edicao"),
                        rs.getObject("dh_inicio", OffsetDateTime.class).toInstant(),
                        rs.getObject("nr_pontuacao", Integer.class))).stream().findFirst();
    }

    public boolean concluir(UUID id, long usuario, int pontos, Instant agora) {
        return jdbc.update("UPDATE wilddraw_evento_tentativa SET nr_pontuacao=:pontos, dh_conclusao=:agora "
                + "WHERE id_tentativa=:id AND id_usuario=:usuario AND id_regra IS NULL AND nr_pontuacao IS NULL",
                Map.of("id", id, "usuario", usuario, "pontos", pontos, "agora", temporal(agora))) == 1;
    }

    public List<Competidor> ranking(String edicao, int limite) {
        return jdbc.query(RANKING, Map.of("edicao", edicao, "limite", limite),
                (rs,n) -> new Competidor(rs.getLong("id_usuario"), rs.getString("nome"),
                        rs.getInt("nr_pontuacao")));
    }

    public void premiar(String edicao, long usuario, Premio premio) {
        jdbc.update("INSERT INTO wilddraw_evento_premio "
                + "(cd_edicao,id_usuario,nr_posicao,cd_premio,nm_premio,cd_raridade) "
                + "VALUES (:edicao,:usuario,:posicao,:id,:nome,:raridade) ON CONFLICT DO NOTHING",
                Map.of("edicao", edicao, "usuario", usuario, "posicao", premio.getPosicao(),
                        "id", premio.getId(), "nome", premio.getNome(), "raridade", premio.getRaridade()));
    }

    public void registrarPremiacao(String edicao, Instant agora) {
        jdbc.update("UPDATE wilddraw_evento SET dh_premiacao=:agora WHERE cd_edicao=:edicao",
                Map.of("edicao", edicao, "agora", temporal(agora)));
    }

    public List<Item> meusPremios(long usuario) {
        return jdbc.query("SELECT cd_premio,nm_premio,cd_raridade FROM wilddraw_evento_premio "
                + "WHERE id_usuario=:usuario ORDER BY cd_edicao DESC", Map.of("usuario", usuario),
                (rs,n) -> new Item(rs.getString(1), rs.getString(2), rs.getString(3)));
    }

    private static OffsetDateTime temporal(Instant t) { return t.atOffset(ZoneOffset.UTC); }

    @Value public static class Fechamento {
        Instant fim;
        int premios;
        boolean premiado;
    }

    @Value public static class Registro {
        String edicao;
        Instant inicio;
        Integer pontos;
    }

    @Value public static class Competidor {
        long usuario;
        String nome;
        int pontos;
    }
}
