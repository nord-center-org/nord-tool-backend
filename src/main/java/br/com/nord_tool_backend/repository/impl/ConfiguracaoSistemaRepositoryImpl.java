package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.repository.ConfiguracaoSistemaRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** O pool roda com auto-commit desligado: cada operação tem a própria transação. */
@Repository
@Transactional
public class ConfiguracaoSistemaRepositoryImpl implements ConfiguracaoSistemaRepository {

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries queries;

    public ConfiguracaoSistemaRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.queries = queries;
        queries.get("SPS.CONFIGURACAO_SISTEMA");
        queries.get("SPU.CONFIGURACAO_SISTEMA");
        queries.get("SPD.CONFIGURACAO_SISTEMA");
    }

    @Override
    public Optional<String> buscar(String chave) {
        return executor.executar("Erro ao ler a configuração do sistema", () ->
                jdbc.queryForList(queries.get("SPS.CONFIGURACAO_SISTEMA"), new MapSqlParameterSource("chave", chave), String.class)
                        .stream().findFirst());
    }

    @Override
    public void salvar(String chave, String valor, Long idUsuario) {
        executor.executar("Erro ao salvar a configuração do sistema", () ->
                jdbc.update(queries.get("SPU.CONFIGURACAO_SISTEMA"), new MapSqlParameterSource("chave", chave)
                        .addValue("valor", valor).addValue("idUsuario", idUsuario)));
    }

    @Override
    public void remover(String chave) {
        executor.executar("Erro ao apagar a configuração do sistema", () ->
                jdbc.update(queries.get("SPD.CONFIGURACAO_SISTEMA"), new MapSqlParameterSource("chave", chave)));
    }
}
