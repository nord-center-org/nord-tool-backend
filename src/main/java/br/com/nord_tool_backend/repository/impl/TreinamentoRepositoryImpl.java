package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.TreinamentoDto;
import br.com.nord_tool_backend.repository.TreinamentoRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Repository
public class TreinamentoRepositoryImpl implements TreinamentoRepository {

    private static final BeanPropertyRowMapper<ModeloBruto> MODELO = BeanPropertyRowMapper.newInstance(ModeloBruto.class);
    private static final BeanPropertyRowMapper<TreinamentoDto.Registro> REGISTRO = BeanPropertyRowMapper.newInstance(TreinamentoDto.Registro.class);

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries queries;

    public TreinamentoRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.queries = queries;
        for (String q : new String[]{"SPS.TREINAMENTO.MODELOS", "SPS.TREINAMENTO.MODELO_NOME_EM_USO", "SPI.TREINAMENTO.MODELO", "SPU.TREINAMENTO.MODELO",
                "SPD.TREINAMENTO.MODELO", "SPS.TREINAMENTO.REGISTROS", "SPS.TREINAMENTO.CHAVES", "SPI.TREINAMENTO.REGISTRO", "SPD.TREINAMENTO.REGISTRO"}) {
            queries.get(q);
        }
    }

    private static MapSqlParameterSource obra(Long idObra) {
        return new MapSqlParameterSource("idObra", idObra);
    }

    @Override
    public List<ModeloBruto> modelos(Long idObra, Long id) {
        return executor.executar("Erro ao listar os modelos de importação", () ->
                jdbc.query(queries.get("SPS.TREINAMENTO.MODELOS"), obra(idObra).addValue("id", id, Types.BIGINT), MODELO));
    }

    @Override
    public boolean nomeEmUso(Long idObra, String nome, Long idIgnorar) {
        Integer n = executor.executar("Erro ao conferir o nome do modelo", () -> jdbc.queryForObject(queries.get("SPS.TREINAMENTO.MODELO_NOME_EM_USO"),
                obra(idObra).addValue("nome", nome).addValue("id", idIgnorar == null ? -1L : idIgnorar), Integer.class));
        return n != null && n > 0;
    }

    @Override
    public Long inserirModelo(Long idObra, String nome, String config, Long idUsuario) {
        return executor.executar("Erro ao salvar o modelo", () -> jdbc.queryForObject(queries.get("SPI.TREINAMENTO.MODELO"),
                obra(idObra).addValue("nome", nome).addValue("config", config).addValue("idUsuario", idUsuario), Long.class));
    }

    @Override
    public int alterarModelo(Long idObra, Long id, String nome, String config, Long idUsuario) {
        return executor.executar("Erro ao alterar o modelo", () -> jdbc.update(queries.get("SPU.TREINAMENTO.MODELO"),
                obra(idObra).addValue("id", id).addValue("nome", nome).addValue("config", config).addValue("idUsuario", idUsuario)));
    }

    @Override
    public int excluirModelo(Long idObra, Long id) {
        return executor.executar("Erro ao excluir o modelo", () -> jdbc.update(queries.get("SPD.TREINAMENTO.MODELO"), obra(idObra).addValue("id", id)));
    }

    @Override
    public List<TreinamentoDto.Registro> registros(Long idObra) {
        return executor.executar("Erro ao listar os treinamentos", () -> jdbc.query(queries.get("SPS.TREINAMENTO.REGISTROS"), obra(idObra), REGISTRO));
    }

    @Override
    public Set<String> chaves(Long idObra) {
        return executor.executar("Erro ao ler os treinamentos gravados", () ->
                new HashSet<>(jdbc.queryForList(queries.get("SPS.TREINAMENTO.CHAVES"), obra(idObra), String.class)));
    }

    @Override
    public void gravar(Long idObra, List<Linha> linhas, Long idUsuario) {
        if (linhas.isEmpty()) return;
        MapSqlParameterSource[] lote = linhas.stream().map(l -> obra(idObra).addValue("funcionario", l.getFuncionario())
                .addValue("treinamento", l.getTreinamento()).addValue("funcao", l.getFuncao()).addValue("empresa", l.getEmpresa())
                .addValue("documento", l.getDocumento()).addValue("data", l.getData(), Types.VARCHAR).addValue("validade", l.getValidade(), Types.VARCHAR)
                .addValue("ativo", l.isAtivo()).addValue("avaliacao", l.isAvaliacao()).addValue("idUsuario", idUsuario)).toArray(MapSqlParameterSource[]::new);
        executor.executar("Erro ao gravar os treinamentos", () -> jdbc.batchUpdate(queries.get("SPI.TREINAMENTO.REGISTRO"), lote));
    }

    @Override
    public int excluirRegistro(Long idObra, Long id) {
        return executor.executar("Erro ao excluir o registro", () -> jdbc.update(queries.get("SPD.TREINAMENTO.REGISTRO"), obra(idObra).addValue("id", id)));
    }
}
