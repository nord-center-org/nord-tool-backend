package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.PendenciaApartamentoDto;
import br.com.nord_tool_backend.repository.PendenciaApartamentoRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.util.List;
import java.util.Optional;

@Repository
public class PendenciaApartamentoRepositoryImpl implements PendenciaApartamentoRepository {

    private static final BeanPropertyRowMapper<PendenciaApartamentoDto> REGISTRO = BeanPropertyRowMapper.newInstance(PendenciaApartamentoDto.class);
    private static final BeanPropertyRowMapper<PendenciaApartamentoDto.Resumo> RESUMO = BeanPropertyRowMapper.newInstance(PendenciaApartamentoDto.Resumo.class);

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries queries;

    public PendenciaApartamentoRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.queries = queries;
        for (String chave : new String[]{"SPS.PENDENCIA_APTO.APTO_DA_OBRA", "SPS.PENDENCIA_APTO.REGISTROS", "SPS.PENDENCIA_APTO.RESUMO",
                "SPI.PENDENCIA_APTO.INSERIR", "SPS.PENDENCIA_APTO.ARQUIVO"}) {
            queries.get(chave);
        }
    }

    @Override
    public boolean apartamentoDaObra(Long idApartamento, Long idObra) {
        Integer n = executor.executar("Erro ao conferir o apartamento", () -> jdbc.queryForObject(queries.get("SPS.PENDENCIA_APTO.APTO_DA_OBRA"),
                new MapSqlParameterSource("idApartamento", idApartamento).addValue("idObra", idObra), Integer.class));
        return n != null && n > 0;
    }

    @Override
    public List<PendenciaApartamentoDto> registros(Long idObra, Long idApartamento, Long id) {
        return executor.executar("Erro ao listar as marcações do apartamento", () -> jdbc.query(queries.get("SPS.PENDENCIA_APTO.REGISTROS"),
                new MapSqlParameterSource("idObra", idObra).addValue("idApartamento", idApartamento, Types.BIGINT).addValue("id", id, Types.BIGINT), REGISTRO));
    }

    @Override
    public List<PendenciaApartamentoDto.Resumo> resumo(Long idObra) {
        return executor.executar("Erro ao resumir as pendências dos apartamentos", () ->
                jdbc.query(queries.get("SPS.PENDENCIA_APTO.RESUMO"), new MapSqlParameterSource("idObra", idObra), RESUMO));
    }

    @Override
    public Long inserir(Long idObra, Long idApartamento, Long idTorre, String celula, String atividade, String situacao, String descricao, Long idArquivo, Long idUsuario, java.time.LocalDateTime agora) {
        return executor.executar("Erro ao salvar a marcação", () -> jdbc.queryForObject(queries.get("SPI.PENDENCIA_APTO.INSERIR"),
                new MapSqlParameterSource("idObra", idObra).addValue("idApartamento", idApartamento).addValue("idTorre", idTorre)
                        .addValue("celula", celula).addValue("atividade", atividade).addValue("situacao", situacao).addValue("descricao", descricao)
                        .addValue("idArquivo", idArquivo, Types.BIGINT).addValue("idUsuario", idUsuario).addValue("agora", agora.toString()), Long.class));
    }

    @Override
    public Optional<Long> arquivo(Long id, Long idObra) {
        return executor.executar("Erro ao buscar a foto", () -> jdbc.queryForList(queries.get("SPS.PENDENCIA_APTO.ARQUIVO"),
                new MapSqlParameterSource("id", id).addValue("idObra", idObra), Long.class).stream().findFirst());
    }
}
