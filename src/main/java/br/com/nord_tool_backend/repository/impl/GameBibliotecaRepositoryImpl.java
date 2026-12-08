package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.GameCartuchoDto;
import br.com.nord_tool_backend.repository.GameBibliotecaRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class GameBibliotecaRepositoryImpl implements GameBibliotecaRepository {
    private static final String CONTEXTO = "Erro ao acessar a catálogo de jogos";
    private static final String ID = "id";
    private static final String HASH = "hash";
    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries queries;

    private static MapSqlParameterSource dono(Long dono) { return new MapSqlParameterSource("dono", dono); }

    @Override public List<GameCartuchoDto> listar() {
        return executor.executar(CONTEXTO, () -> jdbc.query(queries.get("SPS.GAME.BIBLIOTECA.LISTAR"),
                new MapSqlParameterSource(), (rs, linha) -> ler(rs)));
    }

    @Override public Optional<byte[]> abrir(UUID id) {
        return executor.executar(CONTEXTO, () -> jdbc.query(queries.get("SPS.GAME.BIBLIOTECA.ABRIR"),
                new MapSqlParameterSource(ID, id), (rs, row) -> rs.getBytes("bin_cartucho")).stream().findFirst());
    }

    @Override public void serializarEscritas() {
        executor.executar(CONTEXTO, () -> jdbc.query(queries.get("SPS.GAME.BIBLIOTECA.LOCK"),
                (rs, row) -> Boolean.TRUE));
    }

    @Override public Optional<GameCartuchoDto> buscarPorHash(String hash) {
        return executor.executar(CONTEXTO, () -> jdbc.query(queries.get("SPS.GAME.BIBLIOTECA.HASH"),
                new MapSqlParameterSource(HASH, hash), (rs, linha) -> ler(rs)).stream().findFirst());
    }

    @Override public long[] usoCatalogo() {
        return executor.executar(CONTEXTO, () -> Objects.requireNonNull(jdbc.queryForObject(
                queries.get("SPS.GAME.BIBLIOTECA.USO_CATALOGO"), new MapSqlParameterSource(),
                (rs, row) -> new long[] { rs.getLong(1), rs.getLong(2) })));
    }

    @Override public GameCartuchoDto inserir(Long dono, String nome, byte[] bytes, String hash) {
        MapSqlParameterSource params = dono(dono).addValue(ID, UUID.randomUUID()).addValue("nome", nome)
                .addValue("n", bytes.length).addValue(HASH, hash).addValue("conteudo", bytes);
        return executor.executar(CONTEXTO, () -> jdbc.queryForObject(queries.get("SPI.GAME.BIBLIOTECA.INSERIR"),
                params, (rs, linha) -> ler(rs)));
    }

    @Override public Optional<String> hashDoCartucho(UUID id) {
        return executor.executar(CONTEXTO, () -> jdbc.query(queries.get("SPS.GAME.BIBLIOTECA.HASH_ID"),
                new MapSqlParameterSource(ID, id), (rs, row) -> rs.getString("cd_sha256")).stream().findFirst());
    }

    @Override public Optional<byte[]> capa(UUID id) {
        return executor.executar(CONTEXTO, () -> jdbc.query(queries.get("SPS.GAME.BIBLIOTECA.CAPA"),
                new MapSqlParameterSource(ID, id), (rs, row) -> rs.getBytes("bin_capa")).stream().findFirst());
    }

    @Override public Optional<GameCartuchoDto> trocarCapa(UUID id, byte[] bytes) {
        return executor.executar(CONTEXTO, () -> jdbc.query(queries.get("SPU.GAME.BIBLIOTECA.CAPA"),
                new MapSqlParameterSource(ID, id).addValue("capa", bytes), (rs, row) -> ler(rs)).stream().findFirst());
    }

    @Override public Optional<GameCartuchoDto> renomear(UUID id, String titulo) {
        return executor.executar(CONTEXTO, () -> jdbc.query(queries.get("SPU.GAME.BIBLIOTECA.NOME"),
                new MapSqlParameterSource(ID, id).addValue("titulo", titulo), (rs, row) -> ler(rs)).stream().findFirst());
    }

    @Override public boolean remover(UUID id) {
        return executor.executar(CONTEXTO, () -> jdbc.update(queries.get("SPD.GAME.BIBLIOTECA.REMOVER"),
                new MapSqlParameterSource(ID, id)) > 0);
    }

    private static GameCartuchoDto ler(ResultSet rs) throws SQLException {
        return new GameCartuchoDto(rs.getObject("id_cartucho", UUID.class), rs.getString("nm_arquivo"),
                rs.getInt("nr_bytes"), rs.getString("cd_sha256"), rs.getTimestamp("dh_criacao").toInstant(), rs.getInt("nr_revisao_capa"));
    }
}
