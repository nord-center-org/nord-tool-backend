package br.com.nord_tool_backend.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Arrays;
import java.util.regex.Pattern;

/** Protocolo sem ROM nem identidade do jogador. O checkpoint é imutável e entregue via HTTP. A vaga vem sempre do bilhete. */
final class GameSalaSnesProtocolo {
    private static final Pattern HASH = Pattern.compile("^[0-9a-f]{64}$");
    static final int VAGAS = 5;
    private static final int MASCARA_MAX = 4095;
    private static final int QUADROS_POR_LOTE = 8;
    private static final int LIMITE_QUADROS = 1_300_000;
    // Cinco minutos a 60 Hz. Só máscaras validadas, nunca ROM, vídeo nem estado de emulador.
    private static final int LIMITE_REPLAY = 18_000;
    private static final int PAGINA_REPLAY = 512;
    private final String rom;
    private final EstadoInicialSnes estadoInicial;
    private final String[] motores = new String[VAGAS];
    private final boolean[] sincronizados = new boolean[VAGAS];
    private final boolean[] pal = new boolean[VAGAS];
    private int proximo;
    private int lider;
    private final int[] ultimasEntradas = new int[VAGAS];
    private final int[] estadoControles = new int[VAGAS];
    private boolean quadroDoServidor;
    private boolean relogioServidor;
    private final boolean[] aceitaRelogio = new boolean[VAGAS];
    private final GameSalaSnesRelogio relogio = new GameSalaSnesRelogio();
    private boolean iniciou;
    private int geracao;
    private long[] historico = new long[0];

    GameSalaSnesProtocolo(String rom) {
        this(rom, null);
    }

    GameSalaSnesProtocolo(String rom, EstadoInicialSnes estadoInicial) {
        this.rom = rom;
        this.estadoInicial = estadoInicial;
        Arrays.fill(ultimasEntradas, -1);
    }

    EstadoInicialSnes estadoInicial() { return estadoInicial; }

    ObjectNode informarEstado(ObjectNode mensagem) {
        if (estadoInicial != null) mensagem.put("shaEstado", estadoInicial.digest);
        return mensagem;
    }

    void soltar(int vaga) {
        motores[vaga] = null;
        aceitaRelogio[vaga] = false;
        sincronizados[vaga] = false;
        ultimasEntradas[vaga] = -1;
        estadoControles[vaga] = 0;
    }

    boolean pronto(int vaga, JsonNode no) {
        String hash = no.path("motor").asText("");
        if (vaga < 0 || vaga >= VAGAS || !rom.equals(no.path("sha256").asText("")) || !HASH.matcher(hash).matches()
                || !no.path("pal").isBoolean()) return false;
        if (estadoInicial != null && (!estadoInicial.motor.equals(hash)
                || !estadoInicial.digest.equals(no.path("shaEstado").asText("")))) return false;
        if (iniciou && (!hash.equals(motores[lider]) || no.path("pal").booleanValue() != pal[lider])) return false;
        motores[vaga] = hash;
        aceitaRelogio[vaga] = no.path("relogioServidor").isBoolean() && no.path("relogioServidor").booleanValue();
        pal[vaga] = no.path("pal").booleanValue();
        return true;
    }

    boolean replayDisponivel() { return proximo <= LIMITE_REPLAY; }

    boolean sincronizado(int vaga) { return sincronizados[vaga]; }

    void confirmarSincronia(int vaga) { if (iniciou && motores[vaga] != null) sincronizados[vaga] = true; }

    boolean emPartida() { return iniciou; }

    int lider() { return lider; }

    boolean relogioServidor() { return relogioServidor; }

    int proximo() { return proximo; }

    void promover(int vaga) {
        lider = vaga;
        relogioServidor &= aceitaRelogio[vaga];
        quadroDoServidor = relogioServidor;
    }

    void reiniciar() {
        Arrays.fill(motores, null);
        Arrays.fill(sincronizados, false);
        Arrays.fill(aceitaRelogio, false);
        relogioServidor = false;
        relogio.limpar();
        geracao++;
        historico = new long[0];
        proximo = 0;
        Arrays.fill(ultimasEntradas, -1);
        iniciou = false;
        quadroDoServidor = false;
        Arrays.fill(estadoControles, 0);
    }

    int geracao() { return geracao; }

    ObjectNode inicio(ObjectMapper mapper) {
        return informarEstado(mapper.createObjectNode().put("t", "snes-iniciar").put("geracao", geracao)
                .put("motor", motores[lider]).put("sha256", rom).put("pal", pal[lider])
                .put("replayDisponivel", proximo <= LIMITE_REPLAY).put("relogioServidor", relogioServidor));
    }

    ObjectNode replay(int desde, ObjectMapper mapper) {
        boolean disponivel = iniciou && proximo <= LIMITE_REPLAY;
        ObjectNode pagina = mapper.createObjectNode().put("geracao", geracao)
                .put("disponivel", disponivel).put("ate", proximo);
        ArrayNode quadros = pagina.putArray("quadros");
        if (disponivel && desde < proximo) {
            int fim = Math.min(proximo, desde + PAGINA_REPLAY);
            for (int n = desde; n < fim; n++) {
                long mascara = historico[n];
                ArrayNode quadro = quadros.addArray().add(n);
                for (int vaga = 0; vaga < VAGAS; vaga++) {
                    quadro.add((int) ((mascara >>> (12 * vaga)) & MASCARA_MAX));
                }
            }
        }
        return pagina;
    }

    private void salvarHistorico(ArrayNode quadros, int fim) {
        if (fim > LIMITE_REPLAY) {
            if (historico.length != 0) historico = new long[0];
            return;
        }
        if (historico.length < fim) {
            historico = Arrays.copyOf(historico, Math.min(LIMITE_REPLAY, Math.max(fim, Math.max(64, historico.length * 2))));
        }
        for (JsonNode q : quadros) {
            long mascara = 0;
            for (int vaga = 0; vaga < VAGAS; vaga++) {
                mascara |= ((long) q.get(vaga + 1).intValue()) << (12 * vaga);
            }
            historico[q.get(0).intValue()] = mascara;
        }
    }

    int prontosParaInicioAutomatico(int conectados) {
        if (iniciou || (conectados & (1 << lider)) == 0 || motores[lider] == null) return 0;
        int prontos = 0;
        for (int vaga = 0; vaga < VAGAS; vaga++) {
            if ((conectados & (1 << vaga)) != 0 && motores[lider].equals(motores[vaga]) && pal[lider] == pal[vaga]) {
                prontos |= 1 << vaga;
            }
        }
        return prontos;
    }

    boolean podeIniciar(int ativos) {
        if (iniciou || (ativos & (1 << lider)) == 0) return false;
        for (int vaga = 0; vaga < VAGAS; vaga++) {
            if ((ativos & (1 << vaga)) != 0 && motores[vaga] == null) return false;
        }
        return true;
    }

    boolean iniciar(int ativos) {
        if (!podeIniciar(ativos)) return false;
        for (int vaga = 0; vaga < VAGAS; vaga++) {
            if (vaga != lider && (ativos & (1 << vaga)) != 0 && (!motores[lider].equals(motores[vaga]) || pal[lider] != pal[vaga])) return false;
        }
        for (int vaga = 0; vaga < VAGAS; vaga++) sincronizados[vaga] = (ativos & (1 << vaga)) != 0;
        iniciou = true;
        relogioServidor = aceitaRelogio[lider];
        quadroDoServidor = relogioServidor;
        relogio.limpar();
        return true;
    }

    ObjectNode entrada(int vaga, JsonNode no, ObjectMapper mapper) {
        if (!iniciou || vaga < 0 || (vaga == lider && !relogioServidor) || vaga >= VAGAS || !sincronizados[vaga]) return null;
        int seq = inteiro(no.path("n"), LIMITE_QUADROS);
        int mascara = inteiro(no.path("mask"), MASCARA_MAX);
        if (seq <= ultimasEntradas[vaga] || mascara < 0) return null;
        ultimasEntradas[vaga] = seq;
        estadoControles[vaga] = mascara;
        if (quadroDoServidor) return null;
        return mapper.createObjectNode().put("t", "snes-entrada").put("vaga", vaga).put("n", seq).put("mask", mascara);
    }

    /** O anfitriao marca o ritmo; o servidor aplica as entradas recebidas diretamente. */
    ObjectNode pulso(int vaga, JsonNode no, ObjectMapper mapper) {
        if (!iniciou || vaga != lider) return null;
        int n = inteiro(no.path("n"), LIMITE_QUADROS);
        int q = inteiro(no.path("q"), 4);
        int mascara = inteiro(no.path("mask"), MASCARA_MAX);
        if (n != proximo || q < 1 || mascara < 0 || n + q - 1 > LIMITE_QUADROS) return null;
        estadoControles[lider] = mascara;
        quadroDoServidor = true;
        return emitirQuadros(q, mapper);
    }

    ObjectNode quadroAgendado(long agora, ObjectMapper mapper) {
        if (!iniciou || !relogioServidor || proximo > LIMITE_QUADROS) return null;
        int q = Math.min(relogio.devidos(agora, pal[lider]), LIMITE_QUADROS - proximo + 1);
        return q > 0 ? emitirQuadros(q, mapper) : null;
    }

    private ObjectNode emitirQuadros(int q, ObjectMapper mapper) {
        int n = proximo;
        ArrayNode quadros = mapper.createArrayNode();
        int fim = n + q;
        for (int i = n; i < fim; i++) {
            ArrayNode quadro = quadros.addArray().add(i);
            for (int controle : estadoControles) quadro.add(controle);
        }
        salvarHistorico(quadros, fim);
        proximo = fim;
        return mapper.createObjectNode().put("t", "snes-quadros").put("geracao", geracao).set("d", quadros);
    }

    ObjectNode quadros(int vaga, JsonNode no, ObjectMapper mapper) {
        if (!iniciou || vaga != lider || !no.isArray() || no.isEmpty() || no.size() > QUADROS_POR_LOTE) return null;
        ArrayNode validados = mapper.createArrayNode();
        int esperado = proximo;
        for (JsonNode q : no) {
            if (!q.isArray() || (q.size() != 3 && q.size() != VAGAS + 1)
                    || inteiro(q.get(0), LIMITE_QUADROS) != esperado) return null;
            ArrayNode quadro = validados.addArray().add(esperado++);
            for (int i = 1; i <= VAGAS; i++) {
                int mascara = i < q.size() ? inteiro(q.get(i), MASCARA_MAX) : 0;
                if (mascara < 0) return null;
                quadro.add(mascara);
            }
        }
        quadroDoServidor = false;
        salvarHistorico(validados, esperado);
        proximo = esperado;
        return mapper.createObjectNode().put("t", "snes-quadros").put("geracao", geracao).set("d", validados);
    }

    private static int inteiro(JsonNode no, int max) {
        if (!no.isIntegralNumber() || !no.canConvertToInt()) return -1;
        int n = no.intValue();
        return n >= 0 && n <= max ? n : -1;
    }
}
