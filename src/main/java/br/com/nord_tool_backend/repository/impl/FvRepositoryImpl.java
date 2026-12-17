package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.FvDto;
import br.com.nord_tool_backend.repository.FvRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Repository
public class FvRepositoryImpl implements FvRepository {

    private static final BeanPropertyRowMapper<FvDto.Inicio> INICIO = BeanPropertyRowMapper.newInstance(FvDto.Inicio.class);
    private static final BeanPropertyRowMapper<FvDto.Registro> REGISTRO = BeanPropertyRowMapper.newInstance(FvDto.Registro.class);
    private static final BeanPropertyRowMapper<FvDto.Evento> EVENTO = BeanPropertyRowMapper.newInstance(FvDto.Evento.class);

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries queries;

    public FvRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.queries = queries;
        for (String q : new String[]{"SPS.FV.CONFIG", "SPD.FV.CONFIG_CICLO", "SPI.FV.CONFIG", "SPS.FV.TORRE_DA_OBRA", "SPI.FV.INICIO", "SPI.FV.PENDENCIAS_DO_INICIO",
                "SPS.FV.INICIOS", "SPS.FV.REGISTROS", "SPS.FV.NOME_EM_USO", "SPI.FV.REGISTRO", "SPU.FV.REGISTRO", "SPD.FV.REGISTRO",
                "SPI.FV.EVENTO", "SPS.FV.HISTORICO", "SPS.FV.STATUS_REINSPECOES"}) {
            queries.get(q);
        }
    }

    private static MapSqlParameterSource obra(Long idObra) {
        return new MapSqlParameterSource("idObra", idObra);
    }

    @Override
    public Map<String, List<String>> config(Long idObra) {
        Map<String, List<String>> r = new LinkedHashMap<>();
        executor.executar("Erro ao ler a configuração das FVs", () -> {
            jdbc.query(queries.get("SPS.FV.CONFIG"), obra(idObra), rs -> {
                r.computeIfAbsent(rs.getString("cdCiclo"), k -> new ArrayList<>()).add(rs.getString("nmFv"));
            });
            return null;
        });
        return r;
    }

    @Override
    public void substituirConfig(Long idObra, String ciclo, List<String> fvs, Long idUsuario, LocalDateTime agora) {
        executor.executar("Erro ao salvar a configuração do ciclo", () -> {
            jdbc.update(queries.get("SPD.FV.CONFIG_CICLO"), obra(idObra).addValue("ciclo", ciclo));
            MapSqlParameterSource[] lote = new MapSqlParameterSource[fvs.size()];
            for (int i = 0; i < fvs.size(); i++) {
                lote[i] = obra(idObra).addValue("ciclo", ciclo).addValue("nome", fvs.get(i)).addValue("ordem", i)
                        .addValue("idUsuario", idUsuario).addValue("agora", agora.toString());
            }
            if (lote.length > 0) jdbc.batchUpdate(queries.get("SPI.FV.CONFIG"), lote);
            return null;
        });
    }

    @Override
    public boolean torreDaObra(Long idObra, Long idTorre) {
        Integer n = executor.executar("Erro ao conferir a torre", () ->
                jdbc.queryForObject(queries.get("SPS.FV.TORRE_DA_OBRA"), obra(idObra).addValue("idTorre", idTorre), Integer.class));
        return n != null && n > 0;
    }

    @Override
    public int registrarInicio(Long idObra, Long idTorre, String pavimento, String ciclo, Long idUsuario, LocalDateTime agora, boolean gerarPendencias) {
        MapSqlParameterSource p = obra(idObra).addValue("idTorre", idTorre).addValue("pavimento", pavimento).addValue("ciclo", ciclo)
                .addValue("idUsuario", idUsuario).addValue("agora", agora.toString()).addValue("semPendencias", !gerarPendencias);
        return executor.executar("Erro ao registrar o início do ciclo", () -> {
            List<Long> novo = jdbc.queryForList(queries.get("SPI.FV.INICIO"), p, Long.class);
            if (novo.isEmpty()) return -1;
            if (!gerarPendencias) return 0;
            return jdbc.update(queries.get("SPI.FV.PENDENCIAS_DO_INICIO"), p);
        });
    }

    @Override
    public List<FvDto.Inicio> inicios(Long idObra) {
        return executor.executar("Erro ao ler os inícios de ciclo", () -> jdbc.query(queries.get("SPS.FV.INICIOS"), obra(idObra), INICIO));
    }

    @Override
    public List<FvDto.Registro> registros(Long idObra, Long id) {
        return executor.executar("Erro ao listar as FVs", () ->
                jdbc.query(queries.get("SPS.FV.REGISTROS"), obra(idObra).addValue("id", id, Types.BIGINT), REGISTRO));
    }

    @Override
    public boolean nomeEmUso(Long idTorre, String pavimento, String ciclo, String nome, Long idIgnorar) {
        Integer n = executor.executar("Erro ao conferir o nome da FV", () -> jdbc.queryForObject(queries.get("SPS.FV.NOME_EM_USO"),
                new MapSqlParameterSource("idTorre", idTorre).addValue("pavimento", pavimento).addValue("ciclo", ciclo).addValue("nome", nome)
                        .addValue("id", idIgnorar == null ? -1L : idIgnorar), Integer.class));
        return n != null && n > 0;
    }

    @Override
    public Long inserir(Long idObra, Long idTorre, String pavimento, String ciclo, String nome, String link, String status, Long idOrigem, Long idUsuario,
                        LocalDateTime agora) {
        MapSqlParameterSource p = obra(idObra).addValue("idTorre", idTorre).addValue("pavimento", pavimento).addValue("ciclo", ciclo).addValue("nome", nome)
                .addValue("link", link).addValue("status", status).addValue("idOrigem", idOrigem, Types.BIGINT).addValue("idUsuario", idUsuario)
                .addValue("agora", agora.toString());
        return executor.executar("Erro ao cadastrar a FV", () -> jdbc.queryForObject(queries.get("SPI.FV.REGISTRO"), p, Long.class));
    }

    @Override
    public int alterar(Long idObra, Long id, String nome, String link, String status, Long idUsuario, LocalDateTime agora) {
        MapSqlParameterSource p = obra(idObra).addValue("id", id).addValue("nome", nome).addValue("link", link).addValue("status", status)
                .addValue("idUsuario", idUsuario).addValue("agora", agora.toString());
        return executor.executar("Erro ao salvar a FV", () -> jdbc.update(queries.get("SPU.FV.REGISTRO"), p));
    }

    @Override
    public int excluir(Long idObra, Long id) {
        return executor.executar("Erro ao excluir a FV", () -> jdbc.update(queries.get("SPD.FV.REGISTRO"), obra(idObra).addValue("id", id)));
    }

    @Override
    public void registrarEvento(Long idFv, String evento, String de, String para, String link, String observacao, Long idUsuario, LocalDateTime agora) {
        MapSqlParameterSource p = new MapSqlParameterSource("id", idFv).addValue("evento", evento).addValue("de", de, Types.VARCHAR)
                .addValue("para", para).addValue("link", link, Types.VARCHAR).addValue("observacao", observacao, Types.VARCHAR)
                .addValue("idUsuario", idUsuario).addValue("agora", agora.toString());
        executor.executar("Erro ao gravar o histórico da FV", () -> jdbc.update(queries.get("SPI.FV.EVENTO"), p));
    }

    @Override
    public List<FvDto.Evento> historico(Long idObra, Long idFv) {
        return executor.executar("Erro ao ler o histórico da FV", () ->
                jdbc.query(queries.get("SPS.FV.HISTORICO"), obra(idObra).addValue("id", idFv), EVENTO));
    }

    @Override
    public List<String> statusDasReinspecoes(Long idObra, Long idOrigem) {
        return executor.executar("Erro ao ler as reinspeções da FV", () ->
                jdbc.queryForList(queries.get("SPS.FV.STATUS_REINSPECOES"), obra(idObra).addValue("id", idOrigem), String.class));
    }
}
