package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.LoteCeramicaDto;
import br.com.nord_tool_backend.form.LoteCeramicaForm;
import br.com.nord_tool_backend.repository.LoteCeramicaRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.util.List;
import java.util.Optional;

@Repository
public class LoteCeramicaRepositoryImpl implements LoteCeramicaRepository {

    private static final BeanPropertyRowMapper<LoteCeramicaDto> LOTE = BeanPropertyRowMapper.newInstance(LoteCeramicaDto.class);

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final String qListar;
    private final String qInserir;
    private final String qAlterar;
    private final String qExcluir;

    public LoteCeramicaRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.qListar = queries.get("SPS.LOTE_CERAMICA.LISTAR");
        this.qInserir = queries.get("SPI.LOTE_CERAMICA.INSERIR");
        this.qAlterar = queries.get("SPU.LOTE_CERAMICA.ALTERAR");
        this.qExcluir = queries.get("SPD.LOTE_CERAMICA.EXCLUIR");
    }

    @Override
    public List<LoteCeramicaDto> listar(Long idObra) {
        return executor.executar("Erro ao listar os lotes de cerâmica", () ->
                jdbc.query(qListar, new MapSqlParameterSource("idObra", idObra).addValue("id", null, Types.BIGINT), LOTE));
    }

    @Override
    public Optional<LoteCeramicaDto> buscar(Long id, Long idObra) {
        return executor.executar("Erro ao buscar o lote de cerâmica", () ->
                jdbc.query(qListar, new MapSqlParameterSource("idObra", idObra).addValue("id", id, Types.BIGINT), LOTE).stream().findFirst());
    }

    @Override
    public Long inserir(Long idObra, LoteCeramicaForm form, Long idUsuario) {
        return executor.executar("Erro ao salvar o lote de cerâmica", () ->
                jdbc.queryForObject(qInserir, parametros(form).addValue("idObra", idObra).addValue("idUsuario", idUsuario), Long.class));
    }

    @Override
    public int alterar(Long id, Long idObra, LoteCeramicaForm form, Long idUsuario) {
        return executor.executar("Erro ao alterar o lote de cerâmica", () ->
                jdbc.update(qAlterar, parametros(form).addValue("id", id).addValue("idObra", idObra).addValue("idUsuario", idUsuario)));
    }

    @Override
    public int excluir(Long id, Long idObra) {
        return executor.executar("Erro ao excluir o lote de cerâmica", () ->
                jdbc.update(qExcluir, new MapSqlParameterSource("id", id).addValue("idObra", idObra)));
    }

    private static String texto(String s) {
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }

    private static MapSqlParameterSource parametros(LoteCeramicaForm f) {
        return new MapSqlParameterSource()
                .addValue("torre", texto(f.getTorre()))
                .addValue("pavimento", texto(f.getPavimento()))
                .addValue("ambiente", texto(f.getAmbiente()))
                .addValue("fornecedor", texto(f.getFornecedor()))
                .addValue("produto", texto(f.getProduto()))
                .addValue("lote", texto(f.getLote()))
                .addValue("tonalidade", texto(f.getTonalidade()))
                .addValue("calibre", texto(f.getCalibre()))
                .addValue("dataFabricacao", texto(f.getDataFabricacao()), Types.VARCHAR)
                .addValue("dataRecebimento", texto(f.getDataRecebimento()), Types.VARCHAR)
                .addValue("qtdRecebida", f.getQtdRecebida())
                .addValue("qtdAplicada", f.getQtdAplicada())
                .addValue("notaFiscal", texto(f.getNotaFiscal()))
                .addValue("status", f.getStatus())
                .addValue("observacoes", texto(f.getObservacoes()));
    }
}
