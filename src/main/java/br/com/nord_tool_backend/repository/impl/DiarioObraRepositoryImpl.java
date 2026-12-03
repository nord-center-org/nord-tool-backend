package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.DiarioObraDto;
import br.com.nord_tool_backend.dto.DiarioObraFotoDto;
import br.com.nord_tool_backend.repository.DiarioObraRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public class DiarioObraRepositoryImpl implements DiarioObraRepository {

    private static final BeanPropertyRowMapper<DiarioObraDto> DIA = BeanPropertyRowMapper.newInstance(DiarioObraDto.class);
    private static final BeanPropertyRowMapper<DiarioObraFotoDto> FOTO = BeanPropertyRowMapper.newInstance(DiarioObraFotoDto.class);

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries queries;

    public DiarioObraRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.queries = queries;
        queries.get("SPS.DIARIO_OBRA.LISTA");
    }

    private List<DiarioObraDto> consultar(Long idObra, LocalDate de, LocalDate ate, Long id) {
        return jdbc.query(queries.get("SPS.DIARIO_OBRA.LISTA"), new MapSqlParameterSource("idObra", idObra)
                .addValue("de", de, Types.DATE).addValue("ate", ate, Types.DATE).addValue("id", id, Types.BIGINT), DIA);
    }

    @Override
    public List<DiarioObraDto> listar(Long idObra, LocalDate de, LocalDate ate) {
        return executor.executar("Erro ao listar o diário de obra", () -> consultar(idObra, de, ate, null));
    }

    @Override
    public Optional<DiarioObraDto> buscar(Long idObra, Long id) {
        return executor.executar("Erro ao abrir o dia do diário", () -> consultar(idObra, null, null, id).stream().findFirst());
    }

    @Override
    public Optional<Long> doDia(Long idObra, LocalDate dia) {
        return executor.executar("Erro ao procurar o dia do diário", () -> jdbc.queryForList(queries.get("SPS.DIARIO_OBRA.DO_DIA"),
                new MapSqlParameterSource("idObra", idObra).addValue("dtDia", dia, Types.DATE), Long.class).stream().findFirst());
    }

    @Override
    public Optional<Long> inserir(Long idObra, LocalDate dia, String resumo, Long idUsuario) {
        return executor.executar("Erro ao abrir o dia do diário", () -> jdbc.queryForList(queries.get("SPI.DIARIO_OBRA"),
                new MapSqlParameterSource("idObra", idObra).addValue("dtDia", dia, Types.DATE).addValue("txResumo", resumo)
                        .addValue("idUsuario", idUsuario), Long.class).stream().findFirst());
    }

    @Override
    public void alterarResumo(Long id, String resumo) {
        executor.executar("Erro ao salvar o resumo do dia", () -> jdbc.update(queries.get("SPU.DIARIO_OBRA.RESUMO"),
                new MapSqlParameterSource("id", id).addValue("txResumo", resumo)));
    }

    @Override
    public int fechar(Long id, Long idArquivoPdf, Long idUsuario) {
        return executor.executar("Erro ao fechar o dia", () -> jdbc.update(queries.get("SPU.DIARIO_OBRA.FECHAR"),
                new MapSqlParameterSource("id", id).addValue("idArquivo", idArquivoPdf).addValue("idUsuario", idUsuario)));
    }

    @Override
    public void reabrir(Long id) {
        executor.executar("Erro ao reabrir o dia", () -> jdbc.update(queries.get("SPU.DIARIO_OBRA.REABRIR"), new MapSqlParameterSource("id", id)));
    }

    @Override
    public void excluir(Long id) {
        executor.executar("Erro ao apagar o dia", () -> jdbc.update(queries.get("SPD.DIARIO_OBRA"), new MapSqlParameterSource("id", id)));
    }

    @Override
    public List<DiarioObraFotoDto> fotos(Collection<Long> idsDiario) {
        if (idsDiario.isEmpty()) return List.of();
        return executor.executar("Erro ao listar as fotos do diário", () ->
                jdbc.query(queries.get("SPS.DIARIO_OBRA.FOTOS"), new MapSqlParameterSource("ids", idsDiario), FOTO));
    }

    @Override
    public Optional<DiarioObraFotoDto> foto(Long idFoto) {
        return executor.executar("Erro ao abrir a foto do diário", () ->
                jdbc.query(queries.get("SPS.DIARIO_OBRA.FOTO"), new MapSqlParameterSource("id", idFoto), FOTO).stream().findFirst());
    }

    @Override
    public Long inserirFoto(Long idDiario, Long idArquivo, String legenda, Long idUsuario) {
        return executor.executar("Erro ao guardar a foto do diário", () -> jdbc.queryForObject(queries.get("SPI.DIARIO_OBRA.FOTO"),
                new MapSqlParameterSource("idDiario", idDiario).addValue("idArquivo", idArquivo).addValue("txLegenda", legenda)
                        .addValue("idUsuario", idUsuario), Long.class));
    }

    @Override
    public void alterarFoto(Long idFoto, String legenda, int ordem) {
        executor.executar("Erro ao salvar a foto do diário", () -> jdbc.update(queries.get("SPU.DIARIO_OBRA.FOTO"),
                new MapSqlParameterSource("id", idFoto).addValue("txLegenda", legenda).addValue("nrOrdem", ordem)));
    }

    @Override
    public void excluirFoto(Long idFoto) {
        executor.executar("Erro ao apagar a foto do diário", () -> jdbc.update(queries.get("SPD.DIARIO_OBRA.FOTO"), new MapSqlParameterSource("id", idFoto)));
    }
}
