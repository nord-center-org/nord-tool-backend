package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.SacChamadoDto;
import br.com.nord_tool_backend.dto.SacImagemDto;
import br.com.nord_tool_backend.dto.SacMensagemDto;
import br.com.nord_tool_backend.repository.SacRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

@Repository
public class SacRepositoryImpl implements SacRepository {

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries queries;

    public SacRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.queries = queries;
        // Falha cedo se alguma query faltar no catálogo.
        for (String chave : new String[]{"SPS.SAC.LISTAR", "SPS.SAC.CONCLUIDOS", "SPS.SAC.BUSCAR", "SPS.SAC.IMAGENS", "SPI.SAC.INSERIR",
            "SPU.SAC.RESPONDER", "SPU.SAC.REABRIR", "SPS.SAC.MENSAGENS", "SPI.SAC.MENSAGEM.INSERIR"}) {
            queries.get(chave);
        }
    }

    private String q(String chave) {
        return queries.get(chave);
    }

    @Override
    public List<SacChamadoDto> listar(Long idUsuario) {
        return executor.executar("Erro ao listar chamados do SAC", () ->
                jdbc.query(q("SPS.SAC.LISTAR"), new MapSqlParameterSource().addValue("idUsuario", idUsuario, Types.BIGINT),
                        BeanPropertyRowMapper.newInstance(SacChamadoDto.class)));
    }

    @Override
    public List<SacChamadoDto> concluidos(Long idUsuario, Long antesDe, int limite) {
        return executor.executar("Erro ao listar chamados concluídos do SAC", () ->
                jdbc.query(q("SPS.SAC.CONCLUIDOS"), new MapSqlParameterSource().addValue("idUsuario", idUsuario, Types.BIGINT)
                                .addValue("antesDe", antesDe, Types.BIGINT).addValue("limite", limite),
                        BeanPropertyRowMapper.newInstance(SacChamadoDto.class)));
    }

    @Override
    public Optional<SacChamadoDto> buscar(Long id) {
        return executor.executar("Erro ao buscar chamado do SAC", () ->
                jdbc.query(q("SPS.SAC.BUSCAR"), new MapSqlParameterSource("id", id),
                        BeanPropertyRowMapper.newInstance(SacChamadoDto.class)).stream().findFirst());
    }

    @Override
    public List<SacImagemDto> imagens(List<Long> idsChamados) {
        if (idsChamados.isEmpty()) return Collections.emptyList();
        return executor.executar("Erro ao listar imagens do SAC", () ->
                jdbc.query(q("SPS.SAC.IMAGENS"), new MapSqlParameterSource("ids", idsChamados), BeanPropertyRowMapper.newInstance(SacImagemDto.class)));
    }

    @Override
    public Optional<SacImagemDto> imagem(Long idImagem) {
        return executor.executar("Erro ao buscar imagem do SAC", () ->
                jdbc.query(q("SPS.SAC.IMAGEM"), new MapSqlParameterSource("id", idImagem), BeanPropertyRowMapper.newInstance(SacImagemDto.class)).stream().findFirst());
    }

    @Override
    public Long inserir(Long idUsuario, String nmTitulo, String txDescricao, String txTela, String cdTipo) {
        return executor.executar("Erro ao abrir chamado do SAC", () ->
                jdbc.queryForObject(q("SPI.SAC.INSERIR"), new MapSqlParameterSource()
                        .addValue("idUsuario", idUsuario).addValue("nmTitulo", nmTitulo)
                        .addValue("txDescricao", txDescricao).addValue("txTela", txTela, Types.VARCHAR)
                        .addValue("cdTipo", cdTipo), Long.class));
    }

    @Override
    public void inserirImagem(Long idChamado, Long idArquivo, int nrOrdem) {
        executor.executar("Erro ao salvar imagem do SAC", () ->
                jdbc.update(q("SPI.SAC.IMAGEM.INSERIR"), new MapSqlParameterSource()
                        .addValue("idChamado", idChamado).addValue("idArquivo", idArquivo).addValue("nrOrdem", nrOrdem)));
    }

    @Override
    public int responder(Long id, String cdStatus, String txResposta, Long idUsuarioResposta) {
        return executor.executar("Erro ao responder chamado do SAC", () ->
                jdbc.update(q("SPU.SAC.RESPONDER"), new MapSqlParameterSource()
                        .addValue("id", id).addValue("cdStatus", cdStatus)
                        .addValue("txResposta", txResposta, Types.VARCHAR).addValue("idUsuarioResposta", idUsuarioResposta)));
    }

    @Override
    public List<Long> arquivos(Long idChamado) {
        return executor.executar("Erro ao listar arquivos do chamado", () ->
                jdbc.queryForList(q("SPS.SAC.ARQUIVOS"), new MapSqlParameterSource("idChamado", idChamado), Long.class));
    }

    @Override
    public int excluir(Long id) {
        return executor.executar("Erro ao excluir chamado do SAC", () ->
                jdbc.update(q("SPD.SAC.EXCLUIR"), new MapSqlParameterSource("id", id)));
    }

    @Override
    public List<SacChamadoDto> novidades(Long idUsuario) {
        return executor.executar("Erro ao buscar novidades do SAC", () ->
                jdbc.query(q("SPS.SAC.NOVIDADES"), new MapSqlParameterSource("idUsuario", idUsuario), BeanPropertyRowMapper.newInstance(SacChamadoDto.class)));
    }

    @Override
    public int marcarVistos(Long idUsuario, List<Long> ids) {
        if (ids.isEmpty()) return 0;
        return executor.executar("Erro ao marcar chamados como vistos", () ->
                jdbc.update(q("SPU.SAC.VISTO"), new MapSqlParameterSource("idUsuario", idUsuario).addValue("ids", ids)));
    }

    @Override
    public List<SacMensagemDto> mensagens(List<Long> idsChamados) {
        if (idsChamados.isEmpty()) return Collections.emptyList();
        return executor.executar("Erro ao listar a conversa do SAC", () ->
                jdbc.query(q("SPS.SAC.MENSAGENS"), new MapSqlParameterSource("ids", idsChamados), BeanPropertyRowMapper.newInstance(SacMensagemDto.class)));
    }

    @Override
    public void inserirMensagem(Long idChamado, Long idUsuario, String txMensagem) {
        executor.executar("Erro ao gravar mensagem do SAC", () ->
                jdbc.update(q("SPI.SAC.MENSAGEM.INSERIR"), new MapSqlParameterSource()
                        .addValue("idChamado", idChamado).addValue("idUsuario", idUsuario).addValue("txMensagem", txMensagem)));
    }

    @Override
    public int reabrir(Long id) {
        return executor.executar("Erro ao reabrir chamado do SAC", () ->
                jdbc.update(q("SPU.SAC.REABRIR"), new MapSqlParameterSource("id", id)));
    }

    @Override
    public int abertos() {
        return executor.executar("Erro ao contar chamados abertos", () -> {
            Integer n = jdbc.queryForObject(q("SPS.SAC.ABERTOS"), new MapSqlParameterSource(), Integer.class);
            return n == null ? 0 : n;
        });
    }
}
