package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.repository.SolicitacaoExclusaoRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Optional;

/** O pool roda com auto-commit desligado: as gravações entram na transação do serviço. */
@Repository
public class SolicitacaoExclusaoRepositoryImpl implements SolicitacaoExclusaoRepository {

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries q;

    public SolicitacaoExclusaoRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.q = queries;
        for (String chave : new String[]{"SPS.EXCLUSAO.ABERTA", "SPI.EXCLUSAO.PEDIR", "SPU.EXCLUSAO.CANCELAR"}) {
            queries.get(chave);
        }
    }

    @Override
    public Optional<Solicitacao> buscarAberta(Long idUsuario) {
        return executor.executar("Buscar pedido de exclusão", () -> jdbc.query(q.get("SPS.EXCLUSAO.ABERTA"),
                new MapSqlParameterSource("idUsuario", idUsuario), (rs, i) -> new Solicitacao(rs.getLong("id"),
                        rs.getTimestamp("pedido").toLocalDateTime(), rs.getTimestamp("limite").toLocalDateTime())).stream().findFirst());
    }

    @Override
    public void inserir(Long idUsuario, LocalDateTime pedido, LocalDateTime limite) {
        executor.executar("Salvar pedido de exclusão", () -> jdbc.update(q.get("SPI.EXCLUSAO.PEDIR"), new MapSqlParameterSource()
                .addValue("idUsuario", idUsuario).addValue("pedido", Timestamp.valueOf(pedido)).addValue("limite", Timestamp.valueOf(limite))));
    }

    @Override
    public boolean cancelar(Long id, LocalDateTime agora) {
        return executor.executar("Cancelar pedido de exclusão", () -> jdbc.update(q.get("SPU.EXCLUSAO.CANCELAR"),
                new MapSqlParameterSource("id", id).addValue("agora", Timestamp.valueOf(agora))) == 1);
    }
}
