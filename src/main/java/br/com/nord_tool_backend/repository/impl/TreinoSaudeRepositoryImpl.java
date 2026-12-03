package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.DietaPratoDto;
import br.com.nord_tool_backend.dto.MedidaCorporalDto;
import br.com.nord_tool_backend.form.MedidaCorporalForm;
import br.com.nord_tool_backend.repository.TreinoSaudeRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.sql.Types;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public class TreinoSaudeRepositoryImpl implements TreinoSaudeRepository {

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries queries;

    public TreinoSaudeRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.queries = queries;
        queries.get("SPS.TREINO_SAUDE.PERFIL");
    }

    private String q(String chave) {
        return queries.get(chave);
    }

    private static MapSqlParameterSource dono(Long idDono) {
        return new MapSqlParameterSource("idDono", idDono);
    }

    @Override
    public Optional<String> buscarPerfil(Long idDono) {
        return executor.executar("Erro ao buscar o perfil da dieta", () ->
                jdbc.queryForList(q("SPS.TREINO_SAUDE.PERFIL"), dono(idDono), String.class).stream().findFirst());
    }

    @Override
    public void salvarPerfil(Long idDono, String json) {
        executor.executar("Erro ao salvar o perfil da dieta", () -> jdbc.update(q("SPU.TREINO_SAUDE.PERFIL"), dono(idDono).addValue("txPerfil", json)));
    }

    @Override
    public List<DietaPratoDto> listarPratos(Long idDono, LocalDate de, LocalDate ate) {
        return executor.executar("Erro ao listar os pratos", () -> jdbc.query(q("SPS.TREINO_SAUDE.PRATOS"),
                dono(idDono).addValue("de", Date.valueOf(de)).addValue("ate", Date.valueOf(ate)), BeanPropertyRowMapper.newInstance(DietaPratoDto.class)));
    }

    @Override
    public Optional<DietaPratoDto> buscarPrato(Long idDono, Long id) {
        return executor.executar("Erro ao buscar o prato", () -> jdbc.query(q("SPS.TREINO_SAUDE.PRATO"),
                dono(idDono).addValue("id", id), BeanPropertyRowMapper.newInstance(DietaPratoDto.class)).stream().findFirst());
    }

    @Override
    public Long inserirPrato(Long idDono, LocalDate data, String nome, String itensJson) {
        return executor.executar("Erro ao salvar o prato", () -> jdbc.queryForObject(q("SPI.TREINO_SAUDE.PRATO"),
                dono(idDono).addValue("dtPrato", Date.valueOf(data)).addValue("nmPrato", nome).addValue("txItens", itensJson), Long.class));
    }

    @Override
    public int excluirPrato(Long idDono, Long id) {
        return executor.executar("Erro ao excluir o prato", () -> jdbc.update(q("SPD.TREINO_SAUDE.PRATO"), dono(idDono).addValue("id", id)));
    }

    @Override
    public List<DietaPratoDto> listarReceitas(Long idDono, Long id) {
        return executor.executar("Erro ao listar as receitas", () -> jdbc.query(q("SPS.TREINO_SAUDE.RECEITAS"),
                dono(idDono).addValue("id", id, Types.BIGINT), BeanPropertyRowMapper.newInstance(DietaPratoDto.class)));
    }

    @Override
    public Long inserirReceita(Long idDono, String nome, String itensJson) {
        return executor.executar("Erro ao salvar a receita", () -> jdbc.queryForObject(q("SPI.TREINO_SAUDE.RECEITA"),
                dono(idDono).addValue("nmPrato", nome).addValue("txItens", itensJson), Long.class));
    }

    @Override
    public int alterarReceita(Long idDono, Long id, String nome, String itensJson) {
        return executor.executar("Erro ao alterar a receita", () -> jdbc.update(q("SPU.TREINO_SAUDE.RECEITA"),
                dono(idDono).addValue("id", id).addValue("nmPrato", nome).addValue("txItens", itensJson)));
    }

    @Override
    public int excluirReceita(Long idDono, Long id) {
        return executor.executar("Erro ao excluir a receita", () -> jdbc.update(q("SPD.TREINO_SAUDE.RECEITA"), dono(idDono).addValue("id", id)));
    }

    @Override
    public List<MedidaCorporalDto> listarMedidas(Long idDono, Long id) {
        return executor.executar("Erro ao listar as medidas", () -> jdbc.query(q("SPS.TREINO_SAUDE.MEDIDAS"),
                dono(idDono).addValue("id", id, Types.BIGINT), BeanPropertyRowMapper.newInstance(MedidaCorporalDto.class)));
    }

    @Override
    public Long salvarMedida(Long idDono, MedidaCorporalForm f) {
        MapSqlParameterSource p = dono(idDono).addValue("dtMedida", Date.valueOf(f.getDtMedida()))
                .addValue("nrPesoKg", f.getNrPesoKg(), Types.NUMERIC).addValue("nrPescocoCm", f.getNrPescocoCm(), Types.NUMERIC)
                .addValue("nrCinturaCm", f.getNrCinturaCm(), Types.NUMERIC).addValue("nrQuadrilCm", f.getNrQuadrilCm(), Types.NUMERIC)
                .addValue("nrPeitoCm", f.getNrPeitoCm(), Types.NUMERIC).addValue("nrBracoCm", f.getNrBracoCm(), Types.NUMERIC)
                .addValue("nrCoxaCm", f.getNrCoxaCm(), Types.NUMERIC).addValue("txObservacao", f.getTxObservacao(), Types.VARCHAR);
        return executor.executar("Erro ao salvar as medidas", () -> jdbc.queryForObject(q("SPU.TREINO_SAUDE.MEDIDA"), p, Long.class));
    }

    @Override
    public int excluirMedida(Long idDono, Long id) {
        return executor.executar("Erro ao excluir as medidas", () -> jdbc.update(q("SPD.TREINO_SAUDE.MEDIDA"), dono(idDono).addValue("id", id)));
    }
}
