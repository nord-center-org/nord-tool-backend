package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.exception.NegocioException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Optional;

@Repository
@Transactional
public class MarketingFilaPrivadaRepository {
    private final JdbcTemplate jdbc;

    public MarketingFilaPrivadaRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private void bloquearFila() {
        // Serializa seleção e orçamento inclusive entre réplicas. Nunca fica aberto durante chamadas ao TikTok.
        jdbc.query("SELECT pg_advisory_xact_lock(725044185)", rs -> null);
    }

    public Optional<Long> existente(Long usuario, Long conta, String midia) {
        return jdbc.query("SELECT q.id_publicacao FROM marketing_fila_privada q JOIN marketing_publicacao p USING (id_publicacao)"
                        + " WHERE p.id_usuario = ? AND p.id_conta = ? AND q.tx_chave_midia = ?",
                (rs, row) -> rs.getLong(1), usuario, conta, midia).stream().findFirst();
    }

    public Long agendar(Long usuario, Long conta, String contaExterna, String midia, String titulo, String legenda,
                        Instant quando, double duracao, boolean marca, boolean ia, byte[] dados) {
        bloquearFila();
        Optional<Long> anterior = existente(usuario, conta, midia);
        if (anterior.isPresent()) return anterior.get();
        Long ativos = jdbc.queryForObject("SELECT COUNT(*) FROM marketing_fila_privada q JOIN marketing_publicacao p USING (id_publicacao)"
                        + " WHERE p.id_usuario = ? AND p.cd_status IN ('AGENDADO','ENVIANDO','PROCESSANDO')", Long.class, usuario);
        if (ativos == null || ativos >= 12) throw new NegocioException("A fila comporta até 12 vídeos. Cancele ou aguarde um deles.");
        Long id = jdbc.queryForObject("INSERT INTO marketing_publicacao"
                        + " (id_usuario, id_conta, tx_titulo, tx_legenda, in_publico, cd_status, tx_aviso)"
                        + " VALUES (?, ?, ?, ?, FALSE, 'AGENDADO', 'Agendado para envio privado.') RETURNING id_publicacao",
                Long.class, usuario, conta, titulo, legenda);
        jdbc.update("INSERT INTO marketing_fila_privada (id_publicacao, tx_conta_externa, tx_chave_midia, dh_agendada,"
                        + " nr_duracao_segundos, in_marca_propria, in_gerado_por_ia, bn_midia) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                id, contaExterna, midia, Timestamp.from(quando), duracao, marca, ia, dados);
        return id;
    }

    public boolean cancelar(Long usuario, Long id) {
        bloquearFila();
        int mudados = jdbc.update("UPDATE marketing_publicacao p SET cd_status='CANCELADO', tx_aviso='Agendamento cancelado.',"
                        + " dh_atualizacao=NOW() WHERE p.id_usuario=? AND p.id_publicacao=? AND p.cd_status='AGENDADO'"
                        + " AND EXISTS (SELECT 1 FROM marketing_fila_privada q WHERE q.id_publicacao=p.id_publicacao)", usuario, id);
        if (mudados > 0) jdbc.update("UPDATE marketing_fila_privada SET bn_midia=NULL WHERE id_publicacao=?", id);
        return mudados > 0;
    }

    public Map<Long, Instant> agendamentos(Long usuario) {
        Map<Long, Instant> datas = new HashMap<>();
        jdbc.query("SELECT q.id_publicacao, q.dh_agendada FROM marketing_fila_privada q JOIN marketing_publicacao p"
                + " USING (id_publicacao) WHERE p.id_usuario=? ORDER BY p.dh_criacao DESC LIMIT 50",
                (rs, row) -> datas.put(rs.getLong(1), rs.getTimestamp(2).toInstant()), usuario);
        return datas;
    }

    public Optional<Trabalho> reservarEnvio() {
        bloquearFila();
        // Previsão conservadora própria. Outras ferramentas podem consumir o limite do TikTok antes.
        List<Trabalho> itens = jdbc.query("SELECT p.id_publicacao, p.id_usuario, p.id_conta, p.tx_titulo, p.tx_legenda,"
                        + " q.bn_midia, q.nr_duracao_segundos, q.in_marca_propria, q.in_gerado_por_ia, q.tx_publish_id"
                        + " FROM marketing_fila_privada q JOIN marketing_publicacao p USING (id_publicacao)"
                        + " WHERE p.cd_status='AGENDADO' AND q.dh_agendada<=NOW() AND q.bn_midia IS NOT NULL"
                        + " AND NOT EXISTS (SELECT 1 FROM marketing_fila_privada a WHERE a.tx_conta_externa=q.tx_conta_externa"
                        + " AND a.dh_tentativa>NOW()-INTERVAL '30 minutes')"
                        + " AND NOT EXISTS (SELECT 1 FROM marketing_fila_privada a JOIN marketing_publicacao pa USING (id_publicacao)"
                        + " WHERE a.tx_conta_externa=q.tx_conta_externa AND a.dh_tentativa>NOW()-INTERVAL '24 hours'"
                        + " AND pa.cd_status IN ('INDETERMINADO','ERRO'))"
                        + " AND (SELECT COUNT(*) FROM marketing_fila_privada a WHERE a.tx_conta_externa=q.tx_conta_externa"
                        + " AND a.dh_tentativa>NOW()-INTERVAL '24 hours')<6"
                        + " ORDER BY q.dh_agendada, p.id_publicacao LIMIT 1 FOR UPDATE OF p SKIP LOCKED",
                (rs, row) -> new Trabalho(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getString(4), rs.getString(5),
                        rs.getBytes(6), rs.getDouble(7), rs.getBoolean(8), rs.getBoolean(9), rs.getString(10)));
        itens.forEach(t -> {
            jdbc.update("UPDATE marketing_fila_privada SET dh_tentativa=NOW() WHERE id_publicacao=?", t.id);
            status(t.id, "ENVIANDO", "Enviando ao TikTok como privado.");
        });
        return itens.stream().findFirst();
    }

    public void registrarId(Long id, String publishId) {
        jdbc.update("UPDATE marketing_fila_privada SET tx_publish_id=? WHERE id_publicacao=?", publishId, id);
    }

    public void processando(Long id) {
        jdbc.update("UPDATE marketing_fila_privada SET bn_midia=NULL, dh_proxima_consulta=NOW() WHERE id_publicacao=?", id);
        status(id, "PROCESSANDO", "TikTok recebeu o envio. Aguardando confirmação, não envie novamente.");
    }

    public Optional<Trabalho> reservarConsulta() {
        bloquearFila();
        List<Trabalho> itens = jdbc.query("SELECT p.id_publicacao, p.id_usuario, p.id_conta, q.tx_publish_id"
                        + " FROM marketing_fila_privada q JOIN marketing_publicacao p USING (id_publicacao)"
                        + " WHERE p.cd_status='PROCESSANDO' AND q.dh_proxima_consulta<=NOW()"
                        + " ORDER BY q.dh_proxima_consulta LIMIT 1 FOR UPDATE OF p SKIP LOCKED",
                (rs, row) -> new Trabalho(rs.getLong(1), rs.getLong(2), rs.getLong(3), null, null, null, 0, false, false, rs.getString(4)));
        itens.forEach(t -> jdbc.update("UPDATE marketing_fila_privada SET dh_proxima_consulta=NOW()+INTERVAL '2 minutes' WHERE id_publicacao=?", t.id));
        return itens.stream().findFirst();
    }

    public void concluir(Long id, String estado, String aviso) {
        jdbc.update("UPDATE marketing_fila_privada SET bn_midia=NULL WHERE id_publicacao=?", id);
        status(id, estado, aviso);
    }

    private void status(Long id, String estado, String aviso) {
        jdbc.update("UPDATE marketing_publicacao SET cd_status=?, tx_aviso=?, dh_atualizacao=NOW() WHERE id_publicacao=?",
                estado, aviso, id);
    }

    public void tratarExpirados() {
        // Nunca inicia outra publicação se um processo caiu após a tentativa. Com ID, consulta somente.
        jdbc.update("UPDATE marketing_publicacao p SET cd_status='PROCESSANDO', dh_atualizacao=NOW(),"
                + " tx_aviso='Envio interrompido. Consultando o identificador registrado no TikTok.'"
                + " FROM marketing_fila_privada q WHERE p.id_publicacao=q.id_publicacao AND p.cd_status='ENVIANDO'"
                + " AND p.dh_atualizacao<NOW()-INTERVAL '15 minutes' AND q.tx_publish_id IS NOT NULL");
        jdbc.update("UPDATE marketing_fila_privada q SET bn_midia=NULL, dh_proxima_consulta=COALESCE(q.dh_proxima_consulta,NOW())"
                + " FROM marketing_publicacao p WHERE p.id_publicacao=q.id_publicacao AND p.cd_status='PROCESSANDO' AND q.bn_midia IS NOT NULL");
        jdbc.update("UPDATE marketing_publicacao p SET cd_status='INDETERMINADO', dh_atualizacao=NOW(),"
                + " tx_aviso='Não foi possível confirmar o envio. Confira no TikTok antes de postar novamente.'"
                + " FROM marketing_fila_privada q WHERE p.id_publicacao=q.id_publicacao AND ((p.cd_status='ENVIANDO'"
                + " AND p.dh_atualizacao<NOW()-INTERVAL '15 minutes') OR (p.cd_status='PROCESSANDO' AND q.dh_tentativa<NOW()-INTERVAL '24 hours'))");
        jdbc.update("UPDATE marketing_publicacao p SET cd_status='CANCELADO', dh_atualizacao=NOW(), tx_aviso='O horário autorizado expirou.'"
                + " FROM marketing_fila_privada q WHERE p.id_publicacao=q.id_publicacao AND p.cd_status='AGENDADO'"
                + " AND q.dh_agendada<NOW()-INTERVAL '24 hours'");
        jdbc.update("UPDATE marketing_fila_privada q SET bn_midia=NULL FROM marketing_publicacao p"
                + " WHERE p.id_publicacao=q.id_publicacao AND q.bn_midia IS NOT NULL AND p.cd_status IN ('INDETERMINADO','CANCELADO')");
    }

    public static final class Trabalho {
        public final Long id, usuario, conta;
        public final String titulo, legenda, publishId;
        public final byte[] dados;
        public final double duracao;
        public final boolean marca, ia;

        Trabalho(Long id, Long usuario, Long conta, String titulo, String legenda, byte[] dados, double duracao,
                 boolean marca, boolean ia, String publishId) {
            this.id=id; this.usuario=usuario; this.conta=conta; this.titulo=titulo; this.legenda=legenda;
            this.dados=dados; this.duracao=duracao; this.marca=marca; this.ia=ia; this.publishId=publishId;
        }
    }
}
