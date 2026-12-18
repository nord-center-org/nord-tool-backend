package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.repository.EmailFilaRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

/**
 * O pool roda com auto-commit desligado: enfileirar entra na transação de quem chama (ou abre uma), e cada passo do job
 * tem a sua, curta, para não segurar a linha enquanto o provedor responde.
 */
@Repository
public class EmailFilaRepositoryImpl implements EmailFilaRepository {

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries q;

    public EmailFilaRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.q = queries;
        for (String chave : new String[]{"SPI.EMAIL.ENFILEIRAR", "SPU.EMAIL.RESERVAR", "SPU.EMAIL.ENVIADO", "SPU.EMAIL.REAGENDAR",
                "SPU.EMAIL.FALHOU", "SPS.EMAIL.PENDENTES"}) {
            queries.get(chave);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void enfileirar(String para, String modelo, String parametrosCifrados, LocalDateTime agora) {
        executor.executar("Enfileirar e-mail", () -> jdbc.update(q.get("SPI.EMAIL.ENFILEIRAR"), new MapSqlParameterSource()
                .addValue("para", para).addValue("modelo", modelo).addValue("parametros", parametrosCifrados)
                .addValue("agora", Timestamp.valueOf(agora))));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<Envio> reservar(LocalDateTime agora, LocalDateTime reservaAte, int limite) {
        return executor.executar("Reservar e-mails pendentes", () -> jdbc.query(q.get("SPU.EMAIL.RESERVAR"),
                new MapSqlParameterSource("agora", Timestamp.valueOf(agora)).addValue("reservaAte", Timestamp.valueOf(reservaAte))
                        .addValue("limite", limite),
                (rs, i) -> new Envio(rs.getLong("id"), rs.getString("para"), rs.getString("modelo"), rs.getString("parametros"),
                        rs.getInt("tentativas"))));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void marcarEnviado(Long id, LocalDateTime agora) {
        executor.executar("Marcar e-mail enviado", () -> jdbc.update(q.get("SPU.EMAIL.ENVIADO"),
                new MapSqlParameterSource("id", id).addValue("agora", Timestamp.valueOf(agora))));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reagendar(Long id, LocalDateTime proxima, String erro) {
        executor.executar("Reagendar e-mail", () -> jdbc.update(q.get("SPU.EMAIL.REAGENDAR"),
                new MapSqlParameterSource("id", id).addValue("proxima", Timestamp.valueOf(proxima)).addValue("erro", erro)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void marcarFalhou(Long id, LocalDateTime agora, String erro) {
        executor.executar("Marcar e-mail com falha", () -> jdbc.update(q.get("SPU.EMAIL.FALHOU"),
                new MapSqlParameterSource("id", id).addValue("agora", Timestamp.valueOf(agora)).addValue("erro", erro)));
    }

    @Override
    @Transactional(readOnly = true)
    public long pendentes() {
        return executor.executar("Contar e-mails pendentes", () -> jdbc.queryForObject(q.get("SPS.EMAIL.PENDENTES"),
                new MapSqlParameterSource(), Long.class));
    }
}
