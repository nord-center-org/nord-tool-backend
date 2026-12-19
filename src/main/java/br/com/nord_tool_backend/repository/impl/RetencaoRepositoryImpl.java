package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.repository.RetencaoRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/** O pool roda com auto-commit desligado: cada operação tem a própria transação, e um grupo que falha não desfaz os outros. */
@Repository
@Transactional
public class RetencaoRepositoryImpl implements RetencaoRepository {

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries queries;

    public RetencaoRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.queries = queries;
        // Falha cedo se algum grupo ficar sem query no catálogo.
        for (Grupo grupo : Grupo.values()) {
            queries.get("SPS.RETENCAO." + grupo.name());
            queries.get("SPD.RETENCAO." + grupo.name());
        }
        queries.get("SPI.RETENCAO.EXECUCAO");
    }

    @Override
    @Transactional(readOnly = true)
    public int contar(Grupo grupo, LocalDateTime antes) {
        Integer n = executor.executar("Erro ao contar dados vencidos", () -> jdbc.queryForObject(
                queries.get("SPS.RETENCAO." + grupo.name()), new MapSqlParameterSource("antes", antes), Integer.class));
        return n == null ? 0 : n;
    }

    @Override
    public int apagar(Grupo grupo, LocalDateTime antes) {
        return executor.executar("Erro ao apagar dados vencidos", () ->
                jdbc.update(queries.get("SPD.RETENCAO." + grupo.name()), new MapSqlParameterSource("antes", antes)));
    }

    @Override
    public void registrar(LocalDateTime inicio, LocalDateTime fim, String situacao, int total, String resumoJson) {
        executor.executar("Erro ao registrar o resumo do expurgo", () -> jdbc.update(queries.get("SPI.RETENCAO.EXECUCAO"),
                new MapSqlParameterSource("inicio", inicio).addValue("fim", fim).addValue("situacao", situacao)
                        .addValue("total", total).addValue("resumo", resumoJson)));
    }
}
