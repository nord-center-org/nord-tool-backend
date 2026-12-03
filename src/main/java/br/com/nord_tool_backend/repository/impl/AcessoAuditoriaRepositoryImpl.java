package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.AcessoAuditoriaDto;
import br.com.nord_tool_backend.repository.AcessoAuditoriaRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public class AcessoAuditoriaRepositoryImpl implements AcessoAuditoriaRepository {

    private static final BeanPropertyRowMapper<AcessoAuditoriaDto> LINHA = BeanPropertyRowMapper.newInstance(AcessoAuditoriaDto.class);

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries queries;

    public AcessoAuditoriaRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.queries = queries;
        queries.get("SPI.ACESSO_AUDITORIA.REGISTRAR");
        queries.get("SPS.ACESSO_AUDITORIA.LISTAR");
    }

    @Override
    public void registrar(List<Mudanca> mudancas, Long idAutor, LocalDateTime agora) {
        if (mudancas.isEmpty()) return;
        executor.executar("Erro ao registrar a auditoria de acessos", () -> {
            MapSqlParameterSource[] lote = mudancas.stream().map(m -> new MapSqlParameterSource()
                    .addValue("idUsuarioAlvo", m.getIdUsuarioAlvo())
                    .addValue("idCargo", m.getIdCargo())
                    .addValue("nmAlvo", m.getNmAlvo())
                    .addValue("cdModulo", m.getCdModulo())
                    .addValue("cdDe", m.getCdDe())
                    .addValue("cdPara", m.getCdPara())
                    .addValue("idAutor", idAutor)
                    .addValue("agora", agora.toString())).toArray(MapSqlParameterSource[]::new);
            jdbc.batchUpdate(queries.get("SPI.ACESSO_AUDITORIA.REGISTRAR"), lote);
            return null;
        });
    }

    @Override
    public List<AcessoAuditoriaDto> listar(int limite) {
        return executor.executar("Erro ao ler a auditoria de acessos",
                () -> jdbc.query(queries.get("SPS.ACESSO_AUDITORIA.LISTAR"), new MapSqlParameterSource("limite", limite), LINHA));
    }
}
