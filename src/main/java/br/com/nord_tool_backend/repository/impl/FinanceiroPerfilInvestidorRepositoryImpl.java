package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.domain.FinanceiroPerfilInvestidor;
import br.com.nord_tool_backend.repository.FinanceiroPerfilInvestidorRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcComDono;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import br.com.nord_tool_backend.security.EscopoDono;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.util.Optional;

@Repository
public class FinanceiroPerfilInvestidorRepositoryImpl implements FinanceiroPerfilInvestidorRepository {

    private final JdbcComDono jdbc;
    private final JdbcExecutor executor;
    private final String qObter;
    private final String qGravar;

    public FinanceiroPerfilInvestidorRepositoryImpl(NamedParameterJdbcTemplate jdbc, EscopoDono escopo, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = new JdbcComDono(jdbc, escopo);
        this.executor = executor;
        this.qObter = queries.get("SPS.FINANCEIRO.PERFIL.OBTER");
        this.qGravar = queries.get("SPI.FINANCEIRO.PERFIL.GRAVAR");
    }

    @Override
    public Optional<FinanceiroPerfilInvestidor> obter() {
        return executor.executar("Erro ao ler o perfil de investidor", () ->
                jdbc.query(qObter, BeanPropertyRowMapper.newInstance(FinanceiroPerfilInvestidor.class)).stream().findFirst());
    }

    @Override
    public void gravar(FinanceiroPerfilInvestidor perfil, Long idUsuario) {
        executor.executar("Erro ao salvar o perfil de investidor", () -> jdbc.update(qGravar, new MapSqlParameterSource()
                .addValue("cdPerfil", perfil.getCdPerfil())
                .addValue("nrPontos", perfil.getNrPontos())
                .addValue("dsRespostas", perfil.getDsRespostas())
                .addValue("cdLiquidez", perfil.getCdLiquidez())
                .addValue("inDividendos", perfil.getInDividendos())
                .addValue("idUsuario", idUsuario, Types.BIGINT)));
    }
}
