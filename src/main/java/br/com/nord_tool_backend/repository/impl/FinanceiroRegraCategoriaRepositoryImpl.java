package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.domain.FinanceiroLancamento;
import br.com.nord_tool_backend.domain.FinanceiroRegraCategoria;
import br.com.nord_tool_backend.repository.FinanceiroRegraCategoriaRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcComDono;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import br.com.nord_tool_backend.security.EscopoDono;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.util.Collection;
import java.util.List;

@Repository
public class FinanceiroRegraCategoriaRepositoryImpl implements FinanceiroRegraCategoriaRepository {

    private final JdbcComDono jdbc;
    private final JdbcExecutor executor;
    private final String qListar;
    private final String qGravar;
    private final String qPendentes;
    private final String qReclassificar;

    public FinanceiroRegraCategoriaRepositoryImpl(NamedParameterJdbcTemplate jdbc, EscopoDono escopo, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = new JdbcComDono(jdbc, escopo);
        this.executor = executor;
        this.qListar = queries.get("SPS.FINANCEIRO.REGRA.LISTAR");
        this.qGravar = queries.get("SPI.FINANCEIRO.REGRA.GRAVAR");
        this.qPendentes = queries.get("SPS.FINANCEIRO.REGRA.PENDENTES");
        this.qReclassificar = queries.get("SPU.FINANCEIRO.REGRA.RECLASSIFICAR");
    }

    @Override
    public List<FinanceiroRegraCategoria> listar() {
        return executor.executar("Erro ao listar as regras de categoria", () ->
                jdbc.query(qListar, BeanPropertyRowMapper.newInstance(FinanceiroRegraCategoria.class)));
    }

    @Override
    public void gravar(FinanceiroRegraCategoria regra, Long idUsuario) {
        executor.executar("Erro ao salvar a regra de categoria", () -> jdbc.update(qGravar, new MapSqlParameterSource()
                .addValue("dsPadrao", regra.getDsPadrao())
                .addValue("cdTipo", regra.getCdTipo())
                .addValue("idCategoria", regra.getIdCategoria())
                .addValue("idUsuarioCriacao", idUsuario, Types.BIGINT)));
    }

    @Override
    public List<FinanceiroLancamento> pendentes(Collection<Long> categorias) {
        if (categorias.isEmpty()) return List.of();
        return executor.executar("Erro ao listar os lançamentos a classificar", () ->
                jdbc.query(qPendentes, new MapSqlParameterSource("categorias", categorias), BeanPropertyRowMapper.newInstance(FinanceiroLancamento.class)));
    }

    @Override
    public int reclassificar(Collection<Long> ids, Collection<Long> categorias, Long idCategoria) {
        if (ids.isEmpty() || categorias.isEmpty()) return 0;
        return executor.executar("Erro ao reclassificar os lançamentos", () -> jdbc.update(qReclassificar, new MapSqlParameterSource()
                .addValue("ids", ids).addValue("categorias", categorias).addValue("idCategoria", idCategoria)));
    }
}
