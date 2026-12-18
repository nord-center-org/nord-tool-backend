package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.repository.AceiteDocumentoRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.Map;

@Repository
public class AceiteDocumentoRepositoryImpl implements AceiteDocumentoRepository {

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries q;

    public AceiteDocumentoRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.q = queries;
        for (String chave : new String[]{"SPS.ACEITE.VIGENTES", "SPS.ACEITE.ACEITAS", "SPI.ACEITE.REGISTRAR"}) {
            queries.get(chave);
        }
    }

    @Override
    public Map<String, Integer> versoesVigentes() {
        return executor.executar("Buscar versões vigentes", () -> mapa(q.get("SPS.ACEITE.VIGENTES"), new MapSqlParameterSource()));
    }

    @Override
    public Map<String, Integer> versoesAceitas(Long idUsuario) {
        return executor.executar("Buscar aceites", () -> mapa(q.get("SPS.ACEITE.ACEITAS"), new MapSqlParameterSource("idUsuario", idUsuario)));
    }

    @Override
    public void registrar(Long idUsuario, String documento, int versao) {
        executor.executar("Salvar aceite", () -> jdbc.update(q.get("SPI.ACEITE.REGISTRAR"), new MapSqlParameterSource()
                .addValue("idUsuario", idUsuario).addValue("documento", documento).addValue("versao", versao)));
    }

    private Map<String, Integer> mapa(String sql, MapSqlParameterSource p) {
        Map<String, Integer> m = new LinkedHashMap<>();
        jdbc.query(sql, p, rs -> {
            m.put(rs.getString("documento"), rs.getInt("versao"));
        });
        return m;
    }
}
