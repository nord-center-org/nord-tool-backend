package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.repository.ExportacaoDadosRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.sql.ResultSetMetaData;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * O pool roda com auto-commit desligado: a gravação tem a própria transação. A leitura usa um cursor (fetch size) dentro
 * de uma transação só de leitura, para o PostgreSQL entregar as linhas aos poucos em vez de carregar tudo.
 */
@Repository
public class ExportacaoDadosRepositoryImpl implements ExportacaoDadosRepository {

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries q;

    static final int LINHAS_POR_LOTE = 500;

    public ExportacaoDadosRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        JdbcTemplate cursor = new JdbcTemplate(jdbc.getJdbcTemplate().getDataSource());
        cursor.setFetchSize(LINHAS_POR_LOTE);
        this.jdbc = new NamedParameterJdbcTemplate(cursor);
        this.executor = executor;
        this.q = queries;
        for (String chave : new String[]{"SPS.EXPORTACAO.ULTIMA", "SPI.EXPORTACAO.CONCLUIDA"}) {
            queries.get(chave);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public void percorrer(String chave, Long idUsuario, Consumer<Map<String, Object>> linha) {
        String sql = q.get(chave);
        executor.executar("Exportar dados", () -> jdbc.query(sql, new MapSqlParameterSource("idUsuario", idUsuario), rs -> {
            ResultSetMetaData meta = rs.getMetaData();
            Map<String, Object> m = new LinkedHashMap<>();
            for (int i = 1; i <= meta.getColumnCount(); i++) m.put(meta.getColumnLabel(i), valor(rs.getObject(i)));
            linha.accept(m);
        }));
    }

    /** Datas viram texto ISO; o resto segue como o driver devolve. */
    static Object valor(Object v) {
        if (v instanceof Timestamp t) return t.toLocalDateTime().toString();
        if (v instanceof java.sql.Date d) return d.toLocalDate().toString();
        if (v instanceof java.sql.Time t) return t.toLocalTime().toString();
        return v;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Arquivo> listarArquivos(String chave, Long idUsuario) {
        String sql = q.get(chave);
        return executor.executar("Listar arquivos exportados", () -> jdbc.query(sql, new MapSqlParameterSource("idUsuario", idUsuario),
                (rs, n) -> new Arquivo(rs.getString("id"), rs.getString("nome"))));
    }

    @Override
    @Transactional(readOnly = true)
    public void copiarConteudo(String chave, Long idUsuario, String id, OutputStream saida) {
        String sql = q.get(chave);
        executor.executar("Exportar arquivo", () -> jdbc.query(sql, new MapSqlParameterSource("idUsuario", idUsuario).addValue("id", id), rs -> {
            try (InputStream in = rs.getBinaryStream("conteudo")) {
                if (in != null) in.transferTo(saida);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }));
    }

    @Override
    public Optional<LocalDateTime> ultimaConclusao(Long idUsuario) {
        return executor.executar("Buscar última exportação", () -> Optional.ofNullable(jdbc.queryForObject(
                q.get("SPS.EXPORTACAO.ULTIMA"), new MapSqlParameterSource("idUsuario", idUsuario), Timestamp.class))
                .map(Timestamp::toLocalDateTime));
    }

    @Override
    @Transactional
    public void registrarConclusao(Long idUsuario, LocalDateTime agora) {
        executor.executar("Registrar exportação", () -> jdbc.update(q.get("SPI.EXPORTACAO.CONCLUIDA"),
                new MapSqlParameterSource("idUsuario", idUsuario).addValue("agora", Timestamp.valueOf(agora))));
    }
}
