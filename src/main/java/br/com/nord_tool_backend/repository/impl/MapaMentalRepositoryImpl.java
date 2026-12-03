package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.MapaMentalDto;
import br.com.nord_tool_backend.repository.MapaMentalRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class MapaMentalRepositoryImpl implements MapaMentalRepository {

    private static final BeanPropertyRowMapper<MapaMentalDto> LINHA = BeanPropertyRowMapper.newInstance(MapaMentalDto.class);

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries queries;

    public MapaMentalRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.queries = queries;
        queries.get("SPS.MAPA_MENTAL.LISTA");
    }

    @Override
    public List<MapaMentalDto> listar(String tipo, Long idUsuario) {
        return executor.executar("Erro ao listar os mapas", () -> jdbc.query(queries.get("SPS.MAPA_MENTAL.LISTA"),
                new MapSqlParameterSource("tipo", tipo).addValue("idUsuario", idUsuario), LINHA));
    }

    @Override
    public Optional<MapaMentalDto> buscar(Long id) {
        return executor.executar("Erro ao abrir o mapa", () ->
                jdbc.query(queries.get("SPS.MAPA_MENTAL"), new MapSqlParameterSource("id", id), LINHA).stream().findFirst());
    }

    @Override
    public long contar(Long idUsuario) {
        return executor.executar("Erro ao contar os mapas", () -> {
            Long n = jdbc.queryForObject(queries.get("SPS.MAPA_MENTAL.CONTAR"), new MapSqlParameterSource("idUsuario", idUsuario), Long.class);
            return n == null ? 0L : n;
        });
    }

    @Override
    public Long inserir(Long idUsuario, String tipo, String titulo, String conteudo) {
        return executor.executar("Erro ao criar o mapa", () -> jdbc.queryForObject(queries.get("SPI.MAPA_MENTAL"),
                new MapSqlParameterSource("idUsuario", idUsuario).addValue("tipo", tipo).addValue("titulo", titulo).addValue("conteudo", conteudo), Long.class));
    }

    @Override
    public int alterar(Long id, Long idUsuario, String titulo, String conteudo, Integer nrVersao) {
        return executor.executar("Erro ao salvar o mapa", () -> jdbc.update(queries.get("SPU.MAPA_MENTAL"),
                new MapSqlParameterSource("id", id).addValue("idUsuario", idUsuario).addValue("titulo", titulo)
                        .addValue("conteudo", conteudo, Types.VARCHAR).addValue("nrVersao", nrVersao)));
    }

    @Override
    public void excluir(Long id) {
        executor.executar("Erro ao excluir o mapa", () -> jdbc.update(queries.get("SPD.MAPA_MENTAL"), new MapSqlParameterSource("id", id)));
    }

    @Override
    public Map<String, Long> ligacoesCronograma(Long idMapa) {
        return executor.executar("Erro ao ler as etapas do fluxo no cronograma", () -> {
            Map<String, Long> m = new LinkedHashMap<>();
            jdbc.query(queries.get("SPS.MAPA_MENTAL.CRONOGRAMA"), new MapSqlParameterSource("idMapa", idMapa),
                    rs -> { m.put(rs.getString("cdNo"), rs.getLong("idCronograma")); });
            return m;
        });
    }

    private static MapSqlParameterSource etapa(EtapaCronograma e) {
        return new MapSqlParameterSource("nome", e.nome()).addValue("status", e.status()).addValue("observacao", e.observacao())
                .addValue("prazo", e.prazo(), Types.DATE).addValue("tag", e.tag());
    }

    @Override
    public Long inserirItemCronograma(Long idDono, EtapaCronograma e) {
        return executor.executar("Erro ao levar a etapa para o cronograma", () ->
                jdbc.queryForObject(queries.get("SPI.MAPA_MENTAL.CRONOGRAMA.ITEM"), etapa(e).addValue("idDono", idDono), Long.class));
    }

    @Override
    public void alterarItemCronograma(Long idCronograma, EtapaCronograma e) {
        executor.executar("Erro ao atualizar a etapa no cronograma", () ->
                jdbc.update(queries.get("SPU.MAPA_MENTAL.CRONOGRAMA.ITEM"), etapa(e).addValue("id", idCronograma)));
    }

    @Override
    public void ligarCronograma(Long idMapa, String cdNo, Long idCronograma) {
        executor.executar("Erro ao ligar a etapa ao cronograma", () -> jdbc.update(queries.get("SPI.MAPA_MENTAL.CRONOGRAMA"),
                new MapSqlParameterSource("idMapa", idMapa).addValue("cdNo", cdNo).addValue("idCronograma", idCronograma)));
    }

    @Override
    public void excluirItensCronograma(Collection<Long> ids) {
        if (ids.isEmpty()) return;
        executor.executar("Erro ao tirar as etapas do cronograma", () ->
                jdbc.update(queries.get("SPD.MAPA_MENTAL.CRONOGRAMA.ITENS"), new MapSqlParameterSource("ids", ids)));
    }
}
