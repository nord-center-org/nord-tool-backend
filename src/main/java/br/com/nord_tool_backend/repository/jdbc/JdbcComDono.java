package br.com.nord_tool_backend.repository.jdbc;

import br.com.nord_tool_backend.security.EscopoDono;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.EmptySqlParameterSource;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.jdbc.support.KeyHolder;

import java.sql.Types;
import java.util.List;
import java.util.Map;

/**
 * O NamedParameterJdbcTemplate dos repositórios de dados por dono: toda chamada recebe o parâmetro {@code :dono}
 * de {@link EscopoDono}, e as queries filtram por {@code id_usuario_dono IS NOT DISTINCT FROM CAST(:dono AS BIGINT)}.
 * Assim nenhum service precisa lembrar de passar o dono, e uma query nova sem o filtro falha no teste de queries.
 */
public class JdbcComDono {

    public static final String DONO = "dono";

    private final NamedParameterJdbcTemplate jdbc;
    private final EscopoDono escopo;

    public JdbcComDono(NamedParameterJdbcTemplate jdbc, EscopoDono escopo) {
        this.jdbc = jdbc;
        this.escopo = escopo;
    }

    private SqlParameterSource comDono(SqlParameterSource base) {
        Long dono = escopo.dono();
        return new SqlParameterSource() {
            @Override public boolean hasValue(String nome) { return DONO.equals(nome) || base.hasValue(nome); }
            @Override public Object getValue(String nome) { return DONO.equals(nome) ? dono : base.getValue(nome); }
            @Override public int getSqlType(String nome) { return DONO.equals(nome) ? Types.BIGINT : base.getSqlType(nome); }
            @Override public String getTypeName(String nome) { return DONO.equals(nome) ? null : base.getTypeName(nome); }
            @Override public String[] getParameterNames() { return base.getParameterNames(); }
        };
    }

    private SqlParameterSource comDono(Map<String, ?> base) { return comDono(new MapSqlParameterSource(base)); }

    public <T> List<T> query(String sql, RowMapper<T> mapper) { return jdbc.query(sql, comDono(new EmptySqlParameterSource()), mapper); }
    public <T> List<T> query(String sql, SqlParameterSource p, RowMapper<T> mapper) { return jdbc.query(sql, comDono(p), mapper); }
    public <T> List<T> query(String sql, Map<String, ?> p, RowMapper<T> mapper) { return jdbc.query(sql, comDono(p), mapper); }
    public void query(String sql, RowCallbackHandler h) { jdbc.query(sql, comDono(new EmptySqlParameterSource()), h); }
    public void query(String sql, SqlParameterSource p, RowCallbackHandler h) { jdbc.query(sql, comDono(p), h); }
    public <T> T queryForObject(String sql, SqlParameterSource p, Class<T> tipo) { return jdbc.queryForObject(sql, comDono(p), tipo); }
    public <T> T queryForObject(String sql, Map<String, ?> p, Class<T> tipo) { return jdbc.queryForObject(sql, comDono(p), tipo); }
    public <T> T queryForObject(String sql, SqlParameterSource p, RowMapper<T> mapper) { return jdbc.queryForObject(sql, comDono(p), mapper); }
    public <T> T queryForObject(String sql, Map<String, ?> p, RowMapper<T> mapper) { return jdbc.queryForObject(sql, comDono(p), mapper); }
    public List<Map<String, Object>> queryForList(String sql, SqlParameterSource p) { return jdbc.queryForList(sql, comDono(p)); }
    public <T> List<T> queryForList(String sql, SqlParameterSource p, Class<T> tipo) { return jdbc.queryForList(sql, comDono(p), tipo); }
    public int update(String sql, SqlParameterSource p) { return jdbc.update(sql, comDono(p)); }
    public int update(String sql, Map<String, ?> p) { return jdbc.update(sql, comDono(p)); }
    public int update(String sql, SqlParameterSource p, KeyHolder keys, String[] colunas) { return jdbc.update(sql, comDono(p), keys, colunas); }
}
