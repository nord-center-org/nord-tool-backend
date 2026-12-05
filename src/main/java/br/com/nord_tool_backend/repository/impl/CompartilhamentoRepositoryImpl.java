package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.AlvosCompartilhamentoDto;
import br.com.nord_tool_backend.dto.CompartilhamentoDto;
import br.com.nord_tool_backend.dto.CompartilhamentoHistoricoDto;
import br.com.nord_tool_backend.repository.CompartilhamentoRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Types;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Repository
@Transactional
public class CompartilhamentoRepositoryImpl implements CompartilhamentoRepository {

    private static final BeanPropertyRowMapper<CompartilhamentoDto> ITEM = BeanPropertyRowMapper.newInstance(CompartilhamentoDto.class);
    private static final BeanPropertyRowMapper<CompartilhamentoHistoricoDto> HISTORICO =
            BeanPropertyRowMapper.newInstance(CompartilhamentoHistoricoDto.class);
    private static final BeanPropertyRowMapper<AlvosCompartilhamentoDto.ObraAlvoDto> OBRA =
            BeanPropertyRowMapper.newInstance(AlvosCompartilhamentoDto.ObraAlvoDto.class);

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries queries;

    public CompartilhamentoRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.queries = queries;
        for (String chave : new String[]{"SPS.COMPARTILHAMENTO.NIVEL", "SPS.COMPARTILHAMENTO.LISTAR", "SPI.COMPARTILHAMENTO",
                "SPI.COMPARTILHAMENTO.HISTORICO", "SPS.COMPARTILHAMENTO.ALVO.USUARIO", "SPS.COMPARTILHAMENTO.ALVO.EQUIPE",
                "SPS.COMPARTILHAMENTO.ALVO.OBRA"}) {
            queries.get(chave);
        }
    }

    private String q(String chave) {
        return queries.get(chave);
    }

    private static MapSqlParameterSource recurso(String recurso, Long id) {
        return new MapSqlParameterSource("recurso", recurso).addValue("id", id);
    }

    private Optional<String> texto(String chave, MapSqlParameterSource p) {
        return jdbc.queryForList(q(chave), p, String.class).stream().filter(Objects::nonNull).findFirst();
    }

    @Override
    public Optional<String> nivel(String recurso, Long id, Long idUsuario) {
        return executor.executar("Erro ao conferir o acesso", () -> texto("SPS.COMPARTILHAMENTO.NIVEL", recurso(recurso, id).addValue("idUsuario", idUsuario)));
    }

    @Override
    public List<CompartilhamentoDto> listar(String recurso, Long id) {
        return executor.executar("Erro ao listar quem tem acesso", () -> jdbc.query(q("SPS.COMPARTILHAMENTO.LISTAR"), recurso(recurso, id), ITEM));
    }

    @Override
    public Optional<String> nivelDoAlvo(String recurso, Long id, String alcance, Long alvo) {
        return executor.executar("Erro ao conferir o acesso", () ->
                texto("SPS.COMPARTILHAMENTO.NIVEL_DO_ALVO", recurso(recurso, id).addValue("alcance", alcance).addValue("alvo", alvo)));
    }

    @Override
    public void definir(String recurso, Long id, String alcance, Long alvo, String nivel, Long autor) {
        executor.executar("Erro ao compartilhar", () -> jdbc.update(q("SPI.COMPARTILHAMENTO"), recurso(recurso, id)
                .addValue("alcance", alcance).addValue("alvo", alvo).addValue("nivel", nivel).addValue("autor", autor)));
    }

    @Override
    public int remover(String recurso, Long id, String alcance, Long alvo) {
        return executor.executar("Erro ao tirar o acesso", () -> jdbc.update(q("SPD.COMPARTILHAMENTO"), recurso(recurso, id)
                .addValue("alcance", alcance).addValue("alvo", alvo)));
    }

    @Override
    public void removerDoRecurso(String recurso, Long id) {
        executor.executar("Erro ao apagar os compartilhamentos", () -> jdbc.update(q("SPD.COMPARTILHAMENTO.DO_RECURSO"), recurso(recurso, id)));
    }

    @Override
    public void registrarHistorico(String recurso, Long id, String alcance, Long alvo, String nmAlvo, String antes, String depois, Long autor) {
        executor.executar("Erro ao registrar o histórico do compartilhamento", () -> jdbc.update(q("SPI.COMPARTILHAMENTO.HISTORICO"),
                recurso(recurso, id).addValue("alcance", alcance).addValue("alvo", alvo).addValue("nmAlvo", nmAlvo)
                        .addValue("antes", antes, Types.VARCHAR).addValue("depois", depois, Types.VARCHAR).addValue("autor", autor, Types.BIGINT)));
    }

    @Override
    public List<CompartilhamentoHistoricoDto> historico(String recurso, Long id) {
        return executor.executar("Erro ao listar o histórico", () -> jdbc.query(q("SPS.COMPARTILHAMENTO.HISTORICO"), recurso(recurso, id), HISTORICO));
    }

    @Override
    public Optional<String> nomeDoAlvo(String alcance, Long alvo) {
        return executor.executar("Erro ao buscar com quem compartilhar", () ->
                texto("SPS.COMPARTILHAMENTO.ALVO." + alcance, new MapSqlParameterSource("alvo", alvo)));
    }

    @Override
    public Optional<String> nomeDoUsuario(Long id) {
        return executor.executar("Erro ao buscar o dono", () -> texto("SPS.COMPARTILHAMENTO.NOME_USUARIO", new MapSqlParameterSource("id", id)));
    }

    @Override
    public List<AlvosCompartilhamentoDto.ObraAlvoDto> obrasDoUsuario(Long idUsuario) {
        return executor.executar("Erro ao listar as obras", () ->
                jdbc.query(q("SPS.COMPARTILHAMENTO.OBRAS_DO_USUARIO"), new MapSqlParameterSource("idUsuario", idUsuario), OBRA));
    }
}
