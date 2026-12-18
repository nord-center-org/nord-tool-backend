package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.repository.SolicitacaoExclusaoRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** O pool roda com auto-commit desligado: as gravações entram na transação do serviço. */
@Repository
public class SolicitacaoExclusaoRepositoryImpl implements SolicitacaoExclusaoRepository {

    private static final int LOTE_ARQUIVOS = 500;

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries q;
    private final List<String> apagar;

    public SolicitacaoExclusaoRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.q = queries;
        for (String chave : new String[]{"SPS.EXCLUSAO.ABERTA", "SPI.EXCLUSAO.PEDIR", "SPU.EXCLUSAO.CANCELAR", "SPS.EXCLUSAO.VENCIDAS",
                "SPS.EXCLUSAO.ARQUIVOS", "SPD.EXCLUSAO.ARQUIVOS", "SPU.EXCLUSAO.ANONIMIZAR", "SPU.EXCLUSAO.ANONIMIZAR_LEGADO",
                "SPU.EXCLUSAO.EXECUTADA"}) {
            queries.get(chave);
        }
        this.apagar = chavesApagar(queries);
    }

    /** SPD.EXCLUSAO.APAGAR.01, 02… em ordem, sem buracos: a ordem respeita as chaves estrangeiras (filhos antes). */
    static List<String> chavesApagar(SqlQueries queries) {
        List<String> chaves = new ArrayList<>();
        for (int i = 1; ; i++) {
            String chave = "SPD.EXCLUSAO.APAGAR.%02d".formatted(i);
            try {
                queries.get(chave);
            } catch (IllegalStateException fim) {
                break;
            }
            chaves.add(chave);
        }
        if (chaves.isEmpty()) throw new IllegalStateException("Nenhuma consulta SPD.EXCLUSAO.APAGAR.* cadastrada");
        return List.copyOf(chaves);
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

    @Override
    public List<Vencida> vencidas(LocalDateTime agora) {
        return executor.executar("Buscar pedidos de exclusão vencidos", () -> jdbc.query(q.get("SPS.EXCLUSAO.VENCIDAS"),
                new MapSqlParameterSource("agora", Timestamp.valueOf(agora)), (rs, i) -> new Vencida(rs.getLong("id"),
                        rs.getLong("id_usuario"), rs.getTimestamp("limite").toLocalDateTime())));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int executar(Long id, Long idUsuario, String hashSenhaDescartavel, LocalDateTime agora) {
        return executor.executar("Executar pedido de exclusão", () -> {
            // Marca primeiro: a linha fica travada até o fim, e um cancelamento no meio do caminho não passa.
            if (jdbc.update(q.get("SPU.EXCLUSAO.EXECUTADA"), new MapSqlParameterSource("id", id)
                    .addValue("agora", Timestamp.valueOf(agora))) != 1) {
                return -1;
            }
            MapSqlParameterSource pessoa = new MapSqlParameterSource("idUsuario", idUsuario);
            List<Long> arquivos = jdbc.queryForList(q.get("SPS.EXCLUSAO.ARQUIVOS"), pessoa, Long.class);
            for (String chave : apagar) {
                jdbc.update(q.get(chave), pessoa);
            }
            for (int i = 0; i < arquivos.size(); i += LOTE_ARQUIVOS) {
                jdbc.update(q.get("SPD.EXCLUSAO.ARQUIVOS"), new MapSqlParameterSource("ids",
                        arquivos.subList(i, Math.min(i + LOTE_ARQUIVOS, arquivos.size()))));
            }
            jdbc.update(q.get("SPU.EXCLUSAO.ANONIMIZAR_LEGADO"), pessoa);
            jdbc.update(q.get("SPU.EXCLUSAO.ANONIMIZAR"), new MapSqlParameterSource("idUsuario", idUsuario)
                    .addValue("hash", hashSenhaDescartavel));
            return arquivos.size();
        });
    }
}
