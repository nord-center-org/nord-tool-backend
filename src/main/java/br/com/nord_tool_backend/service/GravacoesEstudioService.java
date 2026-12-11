package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class GravacoesEstudioService {
    public static final int PARTE = 2 * 1024 * 1024;
    private static final int MAX_VIDEO = 256 * PARTE;
    private static final long MAX_CONTA = 2L * 1024 * 1024 * 1024;
    private static final long MAX_TOTAL = 12L * 1024 * 1024 * 1024;
    private static final Set<String> ORIGENS = Set.of("estudio", "montagem", "edicao", "clipe", "movimento");
    private static final Set<String> MIMES = Set.of("video/webm", "video/mp4", "video/quicktime");
    private static final String CAMPOS = "cd_gravacao,nm_gravacao,cd_origem,nm_mime,nr_bytes,nr_criado_em,nr_duracao,nr_partes,fl_pronto";
    private static final String CHAVE = " WHERE id_usuario=? AND cd_gravacao=?";
    private static final RowMapper<Video> MAPPER = (rs, row) -> new Video(
            rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getInt(5),
            rs.getLong(6), rs.getObject(7, Double.class), rs.getInt(8), rs.getBoolean(9));

    private final JdbcTemplate jdbc;
    private final AutorizacaoService autorizacao;

    @Getter
    @RequiredArgsConstructor
    public static final class Video {
        private final String id;
        private final String nome;
        private final String origem;
        private final String mime;
        private final int tamanho;
        private final long criadoEm;
        private final Double duracao;
        private final int partes;
        private final boolean pronto;
    }

    public List<Video> listar() {
        long dono = dono(Acao.LEITURA);
        return jdbc.query("SELECT " + CAMPOS + " FROM estudio_gravacao WHERE id_usuario=? AND fl_pronto"
                + " ORDER BY nr_criado_em DESC, cd_gravacao DESC", MAPPER, dono);
    }

    @Transactional
    public Video iniciar(String id, String nome, String origem, String mime, int tamanho, long criadoEm, Double duracao) {
        long dono = dono(Acao.ESCRITA);
        validarId(id);
        if (nome == null || nome.isBlank() || nome.length() > 180 || nome.chars().anyMatch(Character::isISOControl)
                || origem == null || !ORIGENS.contains(origem) || mime == null || !MIMES.contains(mime)
                || tamanho <= 0 || tamanho > MAX_VIDEO || criadoEm <= 0 || criadoEm > System.currentTimeMillis() + 86400000L
                || (duracao != null && (!Double.isFinite(duracao) || duracao < 0))) {
            throw new EntradaInvalidaException("Metadados inválidos ou gravação acima de 512 MB.");
        }
        // Serializa apenas reservas de cota; bytes trafegam em transações curtas e independentes.
        jdbc.query("SELECT pg_advisory_xact_lock(176140541)", rs -> { });
        jdbc.update("DELETE FROM estudio_gravacao WHERE NOT fl_pronto AND dh_atualizacao < now() - interval '48 hours'");
        List<Video> existentes = jdbc.query("SELECT " + CAMPOS + " FROM estudio_gravacao" + CHAVE + " FOR UPDATE", MAPPER, dono, id);
        if (!existentes.isEmpty()) {
            Video v = existentes.get(0);
            if (v.tamanho != tamanho || !v.mime.equals(mime)) {
                throw new EntradaInvalidaException("Já existe uma gravação diferente com este identificador.");
            }
            return v;
        }
        Long conta = jdbc.queryForObject("SELECT COALESCE(sum(nr_bytes),0) FROM estudio_gravacao WHERE id_usuario=?", Long.class, dono);
        Long total = jdbc.queryForObject("SELECT COALESCE(sum(nr_bytes),0) FROM estudio_gravacao", Long.class);
        Integer qtd = jdbc.queryForObject("SELECT count(*) FROM estudio_gravacao WHERE id_usuario=?", Integer.class, dono);
        if (conta + tamanho > MAX_CONTA || total + tamanho > MAX_TOTAL || qtd >= 300) {
            throw new EntradaInvalidaException("O limite de gravações na nuvem foi atingido. A cópia local foi preservada.");
        }
        jdbc.update("INSERT INTO estudio_gravacao (id_usuario,cd_gravacao,nm_gravacao,cd_origem,nm_mime,nr_bytes,nr_criado_em,nr_duracao)"
                + " VALUES (?,?,?,?,?,?,?,?)", dono, id, nome, origem, mime, tamanho, criadoEm, duracao);
        return new Video(id, nome, origem, mime, tamanho, criadoEm, duracao, 0, false);
    }

    @Transactional
    public void enviar(String id, int indice, byte[] bytes) {
        long dono = dono(Acao.ESCRITA);
        Video v = encontrar(dono, id, true);
        int n = totalPartes(v);
        if (indice < 0 || indice >= n || indice > v.partes
                || bytes.length != Math.min(PARTE, v.tamanho - indice * PARTE)) {
            throw new EntradaInvalidaException("Parte fora de ordem ou com tamanho incorreto.");
        }
        if (indice < v.partes) {
            byte[] existente = parte(dono, id, indice);
            if (!java.util.Arrays.equals(existente, bytes)) throw new EntradaInvalidaException("A parte não coincide com a já enviada.");
            return;
        }
        if (indice == 0 && !cabecalho(v.mime, bytes)) throw new EntradaInvalidaException("Formato de vídeo inválido.");
        jdbc.update("INSERT INTO estudio_gravacao_parte (id_usuario,cd_gravacao,nr_parte,arquivo) VALUES (?,?,?,?)", dono, id, indice, bytes);
        jdbc.update("UPDATE estudio_gravacao SET nr_partes=?,fl_pronto=?,dh_atualizacao=now()" + CHAVE,
                indice + 1, indice + 1 == n, dono, id);
    }

    public byte[] baixar(String id, int indice) {
        long dono = dono(Acao.LEITURA);
        Video v = encontrar(dono, id, false);
        if (!v.pronto || indice < 0 || indice >= v.partes) throw ausente();
        return parte(dono, id, indice);
    }

    @Transactional
    public void apagar(String id) {
        long dono = dono(Acao.ESCRITA);
        validarId(id);
        if (jdbc.update("DELETE FROM estudio_gravacao" + CHAVE, dono, id) == 0) throw ausente();
    }

    private byte[] parte(long dono, String id, int indice) {
        return jdbc.query("SELECT arquivo FROM estudio_gravacao_parte" + CHAVE + " AND nr_parte=?",
                (rs, row) -> rs.getBytes(1), dono, id, indice).stream().findFirst().orElseThrow(GravacoesEstudioService::ausente);
    }

    private Video encontrar(long dono, String id, boolean bloqueio) {
        validarId(id);
        return jdbc.query("SELECT " + CAMPOS + " FROM estudio_gravacao" + CHAVE + (bloqueio ? " FOR UPDATE" : ""),
                MAPPER, dono, id).stream().findFirst().orElseThrow(GravacoesEstudioService::ausente);
    }

    private long dono(Acao acao) { return autorizacao.exigir(Modulo.REPERTORIO, acao).getId(); }
    private static int totalPartes(Video v) { return (v.tamanho + PARTE - 1) / PARTE; }
    private static NaoEncontradoException ausente() { return new NaoEncontradoException("Gravação indisponível."); }

    private static void validarId(String id) {
        if (id == null || !id.matches("[A-Za-z0-9_-]{1,64}")) throw ausente();
    }

    static boolean cabecalho(String mime, byte[] b) {
        if ("video/webm".equals(mime)) return b.length >= 4 && b[0] == 0x1a && b[1] == 0x45 && b[2] == (byte) 0xdf && b[3] == (byte) 0xa3;
        return b.length >= 12 && b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p';
    }
}
