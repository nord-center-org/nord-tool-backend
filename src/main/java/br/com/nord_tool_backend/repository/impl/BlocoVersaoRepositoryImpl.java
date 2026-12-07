package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.BlocoVersaoDto;
import br.com.nord_tool_backend.repository.BlocoVersaoRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/** O pool roda com auto-commit desligado: cada operação tem a própria transação (ou entra na do serviço). */
@Repository
@Transactional
public class BlocoVersaoRepositoryImpl implements BlocoVersaoRepository {

    private static final BeanPropertyRowMapper<BlocoVersaoDto> LINHA = BeanPropertyRowMapper.newInstance(BlocoVersaoDto.class);

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries queries;

    public BlocoVersaoRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.queries = queries;
        for (String chave : new String[]{"SPS.BLOCO.VERSAO.ULTIMA", "SPI.BLOCO.VERSAO", "SPD.BLOCO.VERSAO.PODAR",
                "SPS.BLOCO.VERSOES", "SPS.BLOCO.VERSAO", "SPD.BLOCO.VERSAO.DO_RECURSO"}) {
            queries.get(chave);
        }
    }

    private static MapSqlParameterSource recurso(String recurso, Long id) {
        return new MapSqlParameterSource("recurso", recurso).addValue("id", id);
    }

    @Override
    public Optional<UltimaVersao> ultima(String recurso, Long id, int minutosRecente) {
        return executor.executar("Erro ao ler as versões", () ->
                jdbc.query(queries.get("SPS.BLOCO.VERSAO.ULTIMA"), recurso(recurso, id).addValue("minutos", minutosRecente),
                        (rs, i) -> new UltimaVersao(rs.getObject("idAutor") == null ? null : rs.getLong("idAutor"), rs.getBoolean("recente"), rs.getInt("nrVersao")))
                        .stream().findFirst());
    }

    @Override
    public void inserir(String recurso, Long id, int nrVersao, String conteudo, Long idAutor) {
        executor.executar("Erro ao guardar a versão anterior", () ->
                jdbc.update(queries.get("SPI.BLOCO.VERSAO"), recurso(recurso, id).addValue("nrVersao", nrVersao)
                        .addValue("conteudo", conteudo).addValue("tamanho", conteudo.length()).addValue("idAutor", idAutor)));
    }

    @Override
    public void podar(String recurso, Long id, int manter) {
        executor.executar("Erro ao limpar versões antigas", () ->
                jdbc.update(queries.get("SPD.BLOCO.VERSAO.PODAR"), recurso(recurso, id).addValue("manter", manter)));
    }

    @Override
    public List<BlocoVersaoDto> listar(String recurso, Long id) {
        return executor.executar("Erro ao listar as versões", () ->
                jdbc.query(queries.get("SPS.BLOCO.VERSOES"), recurso(recurso, id), LINHA));
    }

    @Override
    public Optional<BlocoVersaoDto> buscar(Long idVersao) {
        return executor.executar("Erro ao abrir a versão", () ->
                jdbc.query(queries.get("SPS.BLOCO.VERSAO"), new MapSqlParameterSource("idVersao", idVersao), LINHA).stream().findFirst());
    }

    @Override
    public void apagarDoRecurso(String recurso, Long id) {
        executor.executar("Erro ao apagar as versões", () ->
                jdbc.update(queries.get("SPD.BLOCO.VERSAO.DO_RECURSO"), recurso(recurso, id)));
    }
}
