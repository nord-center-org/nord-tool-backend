package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.GamesBanimentoDto;
import br.com.nord_tool_backend.dto.GamesDenunciaDto;
import br.com.nord_tool_backend.dto.GamesRecursoDto;
import br.com.nord_tool_backend.repository.GamesModeracaoRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class GamesModeracaoRepositoryImpl implements GamesModeracaoRepository {
    private static final String CONTEXTO = "Erro ao acessar a moderação dos Games";
    private static final String AGORA = "agora";
    private static final String ID = "id";
    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries queries;

    private int alterar(String chave, MapSqlParameterSource params) {
        return executor.executar(CONTEXTO, () -> jdbc.update(queries.get(chave), params));
    }

    @Override public boolean denunciar(Long denunciante, Long denunciado, String local, String sala, String motivo,
                                       String detalhe, LocalDateTime agora) {
        return alterar("SPI.GAMES.MODERACAO.DENUNCIAR", new MapSqlParameterSource("denunciante", denunciante)
                .addValue("denunciado", denunciado).addValue("local", local).addValue("sala", sala)
                .addValue("motivo", motivo).addValue("detalhe", detalhe).addValue(AGORA, agora)) > 0;
    }

    @Override public List<GamesDenunciaDto> denunciasAbertas(LocalDateTime desde, int limitePrioridade) {
        return executor.executar(CONTEXTO, () -> jdbc.query(queries.get("SPS.GAMES.MODERACAO.DENUNCIAS_ABERTAS"),
                new MapSqlParameterSource("desde", desde), (rs, linha) -> denuncia(rs, limitePrioridade)));
    }

    @Override public Optional<GamesDenunciaDto> denunciaAberta(Long id) {
        return executor.executar(CONTEXTO, () -> jdbc.query(queries.get("SPS.GAMES.MODERACAO.DENUNCIA"),
                new MapSqlParameterSource(ID, id), (rs, linha) -> denuncia(rs, Integer.MAX_VALUE)).stream().findFirst());
    }

    @Override public boolean revisar(Long id, String situacao, Long revisor, LocalDateTime agora) {
        return alterar("SPU.GAMES.MODERACAO.REVISAR", new MapSqlParameterSource(ID, id).addValue("situacao", situacao)
                .addValue("revisor", revisor).addValue(AGORA, agora)) > 0;
    }

    @Override public long banir(Long usuario, LocalDateTime inicio, LocalDateTime fim, String motivo, Long denuncia, Long autor) {
        MapSqlParameterSource params = new MapSqlParameterSource("usuario", usuario).addValue("inicio", inicio)
                .addValue("fim", fim).addValue("motivo", motivo).addValue("denuncia", denuncia).addValue("autor", autor);
        return executor.executar(CONTEXTO, () -> Objects.requireNonNull(
                jdbc.queryForObject(queries.get("SPI.GAMES.MODERACAO.BANIR"), params, Long.class)));
    }

    @Override public Optional<GamesBanimentoDto> banimentoVigente(Long usuario, LocalDateTime agora) {
        return executor.executar(CONTEXTO, () -> jdbc.query(queries.get("SPS.GAMES.MODERACAO.BANIMENTO_VIGENTE"),
                new MapSqlParameterSource("usuario", usuario).addValue(AGORA, agora),
                (rs, linha) -> new GamesBanimentoDto(rs.getLong("id_games_banimento"), rs.getLong("id_usuario"),
                        hora(rs, "dh_inicio"), hora(rs, "dh_fim"), rs.getString("cd_motivo"))).stream().findFirst());
    }

    @Override public Optional<Long> titularDoBanimentoVigente(Long id, LocalDateTime agora) {
        return executor.executar(CONTEXTO, () -> jdbc.query(queries.get("SPS.GAMES.MODERACAO.BANIMENTO_TITULAR"),
                new MapSqlParameterSource(ID, id).addValue(AGORA, agora), (rs, linha) -> rs.getLong(1)).stream().findFirst());
    }

    @Override public boolean revogar(Long id, Long autor, LocalDateTime agora) {
        return alterar("SPU.GAMES.MODERACAO.REVOGAR", new MapSqlParameterSource(ID, id).addValue("autor", autor)
                .addValue(AGORA, agora)) > 0;
    }

    @Override public boolean recorrer(Long banimento, Long usuario, String texto, LocalDateTime agora) {
        return alterar("SPI.GAMES.MODERACAO.RECORRER", new MapSqlParameterSource("banimento", banimento)
                .addValue("usuario", usuario).addValue("texto", texto).addValue(AGORA, agora)) > 0;
    }

    @Override public List<GamesRecursoDto> recursosAbertos() {
        return executor.executar(CONTEXTO, () -> jdbc.query(queries.get("SPS.GAMES.MODERACAO.RECURSOS_ABERTOS"),
                new MapSqlParameterSource(), (rs, linha) -> recurso(rs)));
    }

    @Override public Optional<GamesRecursoDto> recursoAberto(Long id) {
        return executor.executar(CONTEXTO, () -> jdbc.query(queries.get("SPS.GAMES.MODERACAO.RECURSO"),
                new MapSqlParameterSource(ID, id), (rs, linha) -> recurso(rs)).stream().findFirst());
    }

    @Override public boolean decidirRecurso(Long id, String situacao, String resposta, Long revisor, LocalDateTime agora) {
        return alterar("SPU.GAMES.MODERACAO.DECIDIR_RECURSO", new MapSqlParameterSource(ID, id)
                .addValue("situacao", situacao).addValue("resposta", resposta).addValue("revisor", revisor)
                .addValue(AGORA, agora)) > 0;
    }

    private static LocalDateTime hora(ResultSet rs, String coluna) throws SQLException {
        Timestamp t = rs.getTimestamp(coluna);
        return t == null ? null : t.toLocalDateTime();
    }

    private static GamesDenunciaDto denuncia(ResultSet rs, int limitePrioridade) throws SQLException {
        int denunciantes = rs.getInt("nr_denunciantes");
        return new GamesDenunciaDto(rs.getLong("id_games_denuncia"), rs.getLong("id_usuario_denunciado"),
                rs.getString("cd_local"), rs.getString("cd_sala"), rs.getString("cd_motivo"), rs.getString("tx_detalhe"),
                hora(rs, "dh_criacao"), denunciantes, denunciantes >= limitePrioridade);
    }

    private static GamesRecursoDto recurso(ResultSet rs) throws SQLException {
        return new GamesRecursoDto(rs.getLong("id_games_recurso"), rs.getLong("id_games_banimento"),
                rs.getLong("id_usuario"), hora(rs, "dh_fim"), rs.getString("cd_motivo"), rs.getString("tx_texto"),
                hora(rs, "dh_criacao"));
    }
}
