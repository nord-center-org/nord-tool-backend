package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.ProjetoDto;
import br.com.nord_tool_backend.repository.ProjetoRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public class ProjetoRepositoryImpl implements ProjetoRepository {

    private static final BeanPropertyRowMapper<ProjetoDto.Pessoa> PESSOA = BeanPropertyRowMapper.newInstance(ProjetoDto.Pessoa.class);
    private static final BeanPropertyRowMapper<ProjetoDto.Entrega> ENTREGA = BeanPropertyRowMapper.newInstance(ProjetoDto.Entrega.class);

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries queries;

    public ProjetoRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.queries = queries;
        for (String q : new String[]{"SPS.PROJETO.PESSOAS_ATIVAS", "SPS.PROJETO.ENTREGAS", "SPI.PROJETO.ENTREGA", "SPD.PROJETO.ENTREGA"}) {
            queries.get(q);
        }
    }

    private static MapSqlParameterSource obra(Long idObra) {
        return new MapSqlParameterSource("idObra", idObra);
    }

    @Override
    public List<ProjetoDto.Pessoa> pessoasAtivas(Long idObra) {
        return executor.executar("Erro ao ler os nomes do TRC", () -> jdbc.query(queries.get("SPS.PROJETO.PESSOAS_ATIVAS"), obra(idObra), PESSOA));
    }

    @Override
    public List<ProjetoDto.Entrega> entregas(Long idObra) {
        return executor.executar("Erro ao listar as entregas", () -> jdbc.query(queries.get("SPS.PROJETO.ENTREGAS"), obra(idObra), ENTREGA));
    }

    @Override
    public Long inserir(Long idObra, String projeto, String disciplina, String folha, String pessoa, String funcao, String observacao, Long idUsuario,
                        LocalDateTime agora) {
        MapSqlParameterSource p = obra(idObra).addValue("projeto", projeto).addValue("disciplina", disciplina).addValue("folha", folha)
                .addValue("pessoa", pessoa).addValue("funcao", funcao).addValue("observacao", observacao).addValue("idUsuario", idUsuario)
                .addValue("agora", agora.toString());
        return executor.executar("Erro ao registrar a entrega", () -> jdbc.queryForObject(queries.get("SPI.PROJETO.ENTREGA"), p, Long.class));
    }

    @Override
    public int excluir(Long idObra, Long id) {
        return executor.executar("Erro ao excluir a entrega", () -> jdbc.update(queries.get("SPD.PROJETO.ENTREGA"), obra(idObra).addValue("id", id)));
    }
}
