package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.PendenciaCanteiroDto;
import br.com.nord_tool_backend.repository.PendenciaCanteiroRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Repository
public class PendenciaCanteiroRepositoryImpl implements PendenciaCanteiroRepository {

    private static final BeanPropertyRowMapper<PendenciaCanteiroDto> PENDENCIA = BeanPropertyRowMapper.newInstance(PendenciaCanteiroDto.class);
    private static final BeanPropertyRowMapper<PendenciaCanteiroDto.Registro> REGISTRO = BeanPropertyRowMapper.newInstance(PendenciaCanteiroDto.Registro.class);

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries queries;

    public PendenciaCanteiroRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.queries = queries;
        for (String chave : new String[]{"SPS.PENDENCIA_CANTEIRO.LISTAR", "SPS.PENDENCIA_CANTEIRO.REGISTROS", "SPI.PENDENCIA_CANTEIRO.INSERIR",
                "SPI.PENDENCIA_CANTEIRO.REGISTRO", "SPU.PENDENCIA_CANTEIRO.CORRIGIDA", "SPS.PENDENCIA_CANTEIRO.ARQUIVOS",
                "SPS.PENDENCIA_CANTEIRO.ARQUIVO_DO_REGISTRO", "SPD.PENDENCIA_CANTEIRO.EXCLUIR"}) {
            queries.get(chave);
        }
    }

    private String q(String chave) {
        return queries.get(chave);
    }

    @Override
    public List<PendenciaCanteiroDto> listar(Long idObra, Long id, boolean todas, LocalDate hoje) {
        MapSqlParameterSource p = new MapSqlParameterSource("idObra", idObra).addValue("id", id, Types.BIGINT)
                .addValue("todas", todas).addValue("hoje", hoje.toString());
        return executor.executar("Erro ao listar as pendências de canteiro", () -> {
            Map<Long, PendenciaCanteiroDto> porId = jdbc.query(q("SPS.PENDENCIA_CANTEIRO.LISTAR"), p, PENDENCIA).stream()
                    .collect(Collectors.toMap(PendenciaCanteiroDto::getId, x -> x, (a, b) -> a, LinkedHashMap::new));
            for (PendenciaCanteiroDto.Registro r : jdbc.query(q("SPS.PENDENCIA_CANTEIRO.REGISTROS"), p, REGISTRO)) {
                PendenciaCanteiroDto dono = porId.get(r.getIdPendencia());
                if (dono != null) dono.getRegistros().add(r);
            }
            return new java.util.ArrayList<>(porId.values());
        });
    }

    @Override
    public Long inserir(Long idObra, String local, String descricao, LocalDate hoje, Long idUsuario) {
        return executor.executar("Erro ao salvar a pendência", () -> jdbc.queryForObject(q("SPI.PENDENCIA_CANTEIRO.INSERIR"),
                new MapSqlParameterSource("idObra", idObra).addValue("local", local).addValue("descricao", descricao)
                        .addValue("hoje", hoje.toString()).addValue("idUsuario", idUsuario), Long.class));
    }

    @Override
    public Long inserirRegistro(Long idPendencia, String situacao, Long idArquivo, String observacao, LocalDate hoje, Long idUsuario) {
        return executor.executar("Erro ao salvar o registro da pendência", () -> jdbc.queryForObject(q("SPI.PENDENCIA_CANTEIRO.REGISTRO"),
                new MapSqlParameterSource("idPendencia", idPendencia).addValue("situacao", situacao).addValue("idArquivo", idArquivo, Types.BIGINT)
                        .addValue("observacao", observacao).addValue("hoje", hoje.toString()).addValue("idUsuario", idUsuario), Long.class));
    }

    @Override
    public void marcarCorrigida(Long id, Long idObra, LocalDate hoje) {
        executor.executar("Erro ao marcar a pendência como corrigida", () -> jdbc.update(q("SPU.PENDENCIA_CANTEIRO.CORRIGIDA"),
                new MapSqlParameterSource("id", id).addValue("idObra", idObra).addValue("hoje", hoje.toString())));
    }

    @Override
    public List<Long> arquivos(Long id, Long idObra) {
        return executor.executar("Erro ao buscar as fotos da pendência", () ->
                jdbc.queryForList(q("SPS.PENDENCIA_CANTEIRO.ARQUIVOS"), new MapSqlParameterSource("id", id).addValue("idObra", idObra), Long.class));
    }

    @Override
    public Optional<Long> arquivoDoRegistro(Long idRegistro, Long idObra) {
        return executor.executar("Erro ao buscar a foto", () ->
                jdbc.queryForList(q("SPS.PENDENCIA_CANTEIRO.ARQUIVO_DO_REGISTRO"), new MapSqlParameterSource("id", idRegistro).addValue("idObra", idObra), Long.class)
                        .stream().findFirst());
    }

    @Override
    public int excluir(Long id, Long idObra) {
        return executor.executar("Erro ao excluir a pendência", () ->
                jdbc.update(q("SPD.PENDENCIA_CANTEIRO.EXCLUIR"), new MapSqlParameterSource("id", id).addValue("idObra", idObra)));
    }
}
