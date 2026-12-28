package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.domain.FinanceiroImportacao;
import br.com.nord_tool_backend.domain.FinanceiroLancamento;
import br.com.nord_tool_backend.repository.FinanceiroImportacaoRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcComDono;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import br.com.nord_tool_backend.security.EscopoDono;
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
public class FinanceiroImportacaoRepositoryImpl implements FinanceiroImportacaoRepository {

    private final JdbcComDono jdbc;
    private final JdbcExecutor executor;
    private final String qInserir;
    private final String qTotais;
    private final String qListar;
    private final String qBuscar;
    private final String qDesfazer;
    private final String qContar;
    private final String qDesfeita;
    private final String qCandidatos;
    private final String qConfirmar;
    private final String qRevisado;
    private final String qRevisar;
    private final String qParear;
    private final String qSoltar;
    private final String qSoltarImportacao;

    public FinanceiroImportacaoRepositoryImpl(NamedParameterJdbcTemplate jdbc, EscopoDono escopo, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = new JdbcComDono(jdbc, escopo);
        this.executor = executor;
        this.qInserir = queries.get("SPI.FINANCEIRO.IMPORTACAO.INSERIR");
        this.qTotais = queries.get("SPU.FINANCEIRO.IMPORTACAO.TOTAIS");
        this.qListar = queries.get("SPS.FINANCEIRO.IMPORTACAO.LISTAR");
        this.qBuscar = queries.get("SPS.FINANCEIRO.IMPORTACAO.BUSCAR");
        this.qDesfazer = queries.get("SPD.FINANCEIRO.IMPORTACAO.DESFAZER_LANCAMENTOS");
        this.qContar = queries.get("SPS.FINANCEIRO.IMPORTACAO.CONTAR_LANCAMENTOS");
        this.qDesfeita = queries.get("SPU.FINANCEIRO.IMPORTACAO.DESFEITA");
        this.qCandidatos = queries.get("SPS.FINANCEIRO.CONFERENCIA.CANDIDATOS");
        this.qConfirmar = queries.get("SPU.FINANCEIRO.CONFERENCIA.CONFIRMAR");
        this.qRevisado = queries.get("SPU.FINANCEIRO.CONFERENCIA.REVISADO");
        this.qRevisar = queries.get("SPU.FINANCEIRO.CONFERENCIA.REVISAR");
        this.qParear = queries.get("SPU.FINANCEIRO.TRANSFERENCIA.PAREAR");
        this.qSoltar = queries.get("SPU.FINANCEIRO.TRANSFERENCIA.SOLTAR");
        this.qSoltarImportacao = queries.get("SPU.FINANCEIRO.TRANSFERENCIA.SOLTAR_DA_IMPORTACAO");
    }

    @Override
    public Long inserir(FinanceiroImportacao i) {
        return executor.executar("Erro ao registrar a importação", () -> jdbc.queryForObject(qInserir, new MapSqlParameterSource()
                .addValue("cdFormato", i.getCdFormato())
                .addValue("cdHashArquivo", i.getCdHashArquivo())
                .addValue("idUsuarioCriacao", i.getIdUsuarioCriacao(), Types.BIGINT)
                .addValue("nmConta", i.getNmConta(), Types.VARCHAR), Long.class));
    }

    @Override
    public void gravarTotais(FinanceiroImportacao i) {
        executor.executar("Erro ao registrar a importação", () -> jdbc.update(qTotais, new MapSqlParameterSource()
                .addValue("id", i.getId())
                .addValue("dtInicio", data(i.getDtInicio()), Types.DATE)
                .addValue("dtFim", data(i.getDtFim()), Types.DATE)
                .addValue("qtLinhas", i.getQtLinhas())
                .addValue("qtLancadas", i.getQtLancadas())
                .addValue("qtRepetidas", i.getQtRepetidas())
                .addValue("qtMesFechado", i.getQtMesFechado())
                .addValue("qtAClassificar", i.getQtAClassificar())
                .addValue("qtJaLancadas", n(i.getQtJaLancadas()))
                .addValue("qtTransferencias", n(i.getQtTransferencias()))
                .addValue("qtRevisar", n(i.getQtRevisar()))
                .addValue("qtCategoriasNovas", n(i.getQtCategoriasNovas()))));
    }

    @Override
    public List<FinanceiroImportacao> listar() {
        return executor.executar("Erro ao listar as importações", () ->
                jdbc.query(qListar, BeanPropertyRowMapper.newInstance(FinanceiroImportacao.class)));
    }

    @Override
    public Optional<FinanceiroImportacao> buscar(Long id) {
        return executor.executar("Erro ao buscar a importação", () ->
                jdbc.query(qBuscar, new MapSqlParameterSource("id", id), BeanPropertyRowMapper.newInstance(FinanceiroImportacao.class))
                        .stream().findFirst());
    }

    @Override
    public int desfazerLancamentos(Long id) {
        return executor.executar("Erro ao desfazer a importação", () -> jdbc.update(qDesfazer, new MapSqlParameterSource("id", id)));
    }

    @Override
    public int contarLancamentos(Long id) {
        return executor.executar("Erro ao desfazer a importação", () -> {
            Integer total = jdbc.queryForObject(qContar, new MapSqlParameterSource("id", id), Integer.class);
            return total == null ? 0 : total;
        });
    }

    @Override
    public void marcarDesfeita(Long id) {
        executor.executar("Erro ao desfazer a importação", () -> jdbc.update(qDesfeita, new MapSqlParameterSource("id", id)));
    }

    @Override
    public List<FinanceiroLancamento> candidatos(LocalDate inicio, LocalDate fim) {
        return executor.executar("Erro ao conferir o extrato", () -> jdbc.query(qCandidatos, new MapSqlParameterSource()
                .addValue("inicio", Date.valueOf(inicio)).addValue("fim", Date.valueOf(fim)),
                BeanPropertyRowMapper.newInstance(FinanceiroLancamento.class)));
    }

    @Override
    public void confirmar(Long idLancamento) {
        executor.executar("Erro ao conferir o extrato", () -> jdbc.update(qConfirmar, new MapSqlParameterSource("id", idLancamento)));
    }

    @Override
    public void marcarRevisar(Long idLancamento, String motivo) {
        executor.executar("Erro ao marcar para revisar", () -> jdbc.update(qRevisar, new MapSqlParameterSource()
                .addValue("id", idLancamento).addValue("dsRevisar", motivo)));
    }

    @Override
    public int marcarRevisado(Long idLancamento) {
        return executor.executar("Erro ao marcar como revisado", () -> jdbc.update(qRevisado, new MapSqlParameterSource("id", idLancamento)));
    }

    @Override
    public void parear(Long idLancamento, Long par, Long idCategoria) {
        executor.executar("Erro ao registrar a transferência", () -> jdbc.update(qParear, new MapSqlParameterSource()
                .addValue("id", idLancamento).addValue("par", par).addValue("idCategoria", idCategoria)));
    }

    @Override
    public int soltar(Long idLancamento, Long idCategoria) {
        return executor.executar("Erro ao desfazer a transferência", () -> jdbc.update(qSoltar, new MapSqlParameterSource()
                .addValue("id", idLancamento).addValue("idCategoria", idCategoria)));
    }

    @Override
    public void soltarDaImportacao(Long idImportacao) {
        executor.executar("Erro ao desfazer a importação", () -> jdbc.update(qSoltarImportacao, new MapSqlParameterSource("id", idImportacao)));
    }

    private static int n(Integer v) {
        return v == null ? 0 : v;
    }

    private static Date data(LocalDate d) {
        return d == null ? null : Date.valueOf(d);
    }
}
