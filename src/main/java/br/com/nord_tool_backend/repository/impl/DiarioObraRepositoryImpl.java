package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.DiarioObraDto;
import br.com.nord_tool_backend.dto.DiarioObraEventoDto;
import br.com.nord_tool_backend.dto.DiarioObraFotoDto;
import br.com.nord_tool_backend.dto.ObraSemDiarioDto;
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
import java.util.stream.Collectors;

@Repository
public class DiarioObraRepositoryImpl implements DiarioObraRepository {

    private static final BeanPropertyRowMapper<DiarioObraDto> DIA = BeanPropertyRowMapper.newInstance(DiarioObraDto.class);
    private static final BeanPropertyRowMapper<DiarioObraFotoDto> FOTO = BeanPropertyRowMapper.newInstance(DiarioObraFotoDto.class);
    private static final BeanPropertyRowMapper<DiarioObraEventoDto> EVENTO = BeanPropertyRowMapper.newInstance(DiarioObraEventoDto.class);
    private static final BeanPropertyRowMapper<ObraSemDiarioDto> OBRA = BeanPropertyRowMapper.newInstance(ObraSemDiarioDto.class);

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries queries;

    public DiarioObraRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.queries = queries;
        for (String chave : new String[]{"SPS.DIARIO_OBRA.LISTA", "SPS.DIARIO_OBRA.EVENTOS", "SPI.DIARIO_OBRA.EVENTO",
                "SPU.DIARIO_OBRA.FOTOS_ORDEM", "SPS.DIARIO_OBRA.SEM_REGISTRO", "SPS.DIARIO_OBRA.PESSOAS_OBRA"}) {
            queries.get(chave);
        }
    }

    private List<DiarioObraDto> consultar(Long idObra, LocalDate de, LocalDate ate, Long id, String busca) {
        return jdbc.query(queries.get("SPS.DIARIO_OBRA.LISTA"), new MapSqlParameterSource("idObra", idObra)
                .addValue("de", de, Types.DATE).addValue("ate", ate, Types.DATE).addValue("id", id, Types.BIGINT)
                .addValue("busca", busca, Types.VARCHAR), DIA);
    }

    @Override
    public List<DiarioObraDto> listar(Long idObra, LocalDate de, LocalDate ate, String busca) {
        return executor.executar("Erro ao listar o diário de obra", () -> consultar(idObra, de, ate, null, busca));
    }

    @Override
    public Optional<DiarioObraDto> buscar(Long idObra, Long id) {
        return executor.executar("Erro ao abrir o dia do diário", () -> consultar(idObra, null, null, id, null).stream().findFirst());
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
    public int reabrir(Long id) {
        return executor.executar("Erro ao reabrir o dia", () -> jdbc.update(queries.get("SPU.DIARIO_OBRA.REABRIR"), new MapSqlParameterSource("id", id)));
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

    @Override
    public void ordenarFotos(Long idDiario, List<Long> idsFotos) {
        String csv = idsFotos.stream().map(String::valueOf).collect(Collectors.joining(","));
        executor.executar("Erro ao mudar a ordem das fotos", () -> jdbc.update(queries.get("SPU.DIARIO_OBRA.FOTOS_ORDEM"),
                new MapSqlParameterSource("idDiario", idDiario).addValue("idsCsv", csv)));
    }

    @Override
    public List<DiarioObraEventoDto> eventos(Long idDiario) {
        return executor.executar("Erro ao ler o histórico do dia", () ->
                jdbc.query(queries.get("SPS.DIARIO_OBRA.EVENTOS"), new MapSqlParameterSource("idDiario", idDiario), EVENTO));
    }

    @Override
    public void inserirEvento(Long idDiario, String cdEvento, Long idUsuario, String motivo, Long idArquivoPdf) {
        executor.executar("Erro ao registrar o histórico do dia", () -> jdbc.update(queries.get("SPI.DIARIO_OBRA.EVENTO"),
                new MapSqlParameterSource("idDiario", idDiario).addValue("cdEvento", cdEvento).addValue("idUsuario", idUsuario, Types.BIGINT)
                        .addValue("txMotivo", motivo, Types.VARCHAR).addValue("idArquivo", idArquivoPdf, Types.BIGINT)));
    }

    @Override
    public List<ObraSemDiarioDto> obrasSemRegistro(LocalDate hoje, LocalDate desde) {
        return executor.executar("Erro ao procurar as obras sem o dia registrado", () -> jdbc.query(queries.get("SPS.DIARIO_OBRA.SEM_REGISTRO"),
                new MapSqlParameterSource().addValue("hoje", hoje, Types.DATE).addValue("desde", desde, Types.DATE), OBRA));
    }

    @Override
    public List<Long> pessoasDaObra(Long idObra) {
        return executor.executar("Erro ao listar as pessoas da obra", () -> jdbc.queryForList(queries.get("SPS.DIARIO_OBRA.PESSOAS_OBRA"),
                new MapSqlParameterSource("idObra", idObra), Long.class));
    }
}
