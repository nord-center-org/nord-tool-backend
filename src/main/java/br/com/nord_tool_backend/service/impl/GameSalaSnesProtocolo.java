package br.com.nord_tool_backend.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Arrays;
import java.util.regex.Pattern;

/** Protocolo sem ROM, save ou identidade do jogador. A vaga vem sempre do bilhete. */
final class GameSalaSnesProtocolo {
    private static final Pattern HASH = Pattern.compile("^[0-9a-f]{64}$");
    private static final int MASCARA_MAX = 4095;
    private static final int QUADROS_POR_LOTE = 8;
    private static final int LIMITE_QUADROS = 1_300_000;
    // Cinco minutos a 60 Hz. Só máscaras validadas, nunca ROM, vídeo nem estado de emulador.
    private static final int LIMITE_REPLAY = 18_000;
    private static final int PAGINA_REPLAY = 512;
    private final String rom;
    private final String[] motores = new String[2];
    private final boolean[] pal = new boolean[2];
    private int proximo;
    private int ultimaEntrada = -1;
    private boolean iniciou;
    private int geracao;
    private int[] historico = new int[0];

    GameSalaSnesProtocolo(String rom) { this.rom = rom; }

    boolean pronto(int vaga, JsonNode no) {
        String hash = no.path("motor").asText("");
        if (iniciou || !rom.equals(no.path("sha256").asText("")) || !HASH.matcher(hash).matches()
                || !no.path("pal").isBoolean()) return false;
        motores[vaga] = hash;
        pal[vaga] = no.path("pal").booleanValue();
        return true;
    }

    boolean emPartida() { return iniciou; }

    void reiniciar() {
        Arrays.fill(motores, null);
        geracao++;
        historico = new int[0];
        proximo = 0;
        ultimaEntrada = -1;
        iniciou = false;
    }

    int geracao() { return geracao; }

    ObjectNode inicio(ObjectMapper mapper) {
        return mapper.createObjectNode().put("t", "snes-iniciar").put("geracao", geracao)
                .put("motor", motores[0]).put("sha256", rom).put("pal", pal[0])
                .put("replayDisponivel", proximo <= LIMITE_REPLAY);
    }

    ObjectNode replay(int desde, ObjectMapper mapper) {
        boolean disponivel = iniciou && proximo <= LIMITE_REPLAY;
        ObjectNode pagina = mapper.createObjectNode().put("geracao", geracao)
                .put("disponivel", disponivel).put("ate", proximo);
        ArrayNode quadros = pagina.putArray("quadros");
        if (disponivel && desde < proximo) {
            int fim = Math.min(proximo, desde + PAGINA_REPLAY);
            for (int n = desde; n < fim; n++) {
                int mascara = historico[n];
                quadros.addArray().add(n).add(mascara >>> 12).add(mascara & MASCARA_MAX);
            }
        }
        return pagina;
    }

    private void salvarHistorico(ArrayNode quadros, int fim) {
        if (fim > LIMITE_REPLAY) {
            if (historico.length != 0) historico = new int[0];
            return;
        }
        if (historico.length < fim) {
            historico = Arrays.copyOf(historico, Math.min(LIMITE_REPLAY, Math.max(fim, Math.max(64, historico.length * 2))));
        }
        for (JsonNode q : quadros) {
            historico[q.get(0).intValue()] = (q.get(1).intValue() << 12) | q.get(2).intValue();
        }
    }

    boolean podeIniciar() { return !iniciou && motores[0] != null && motores[1] != null; }

    boolean iniciar() {
        if (!podeIniciar() || !motores[0].equals(motores[1]) || pal[0] != pal[1]) return false;
        iniciou = true;
        return true;
    }

    ObjectNode entrada(int vaga, JsonNode no, ObjectMapper mapper) {
        if (!iniciou || vaga != 1) return null;
        int seq = inteiro(no.path("n"), LIMITE_QUADROS);
        int mascara = inteiro(no.path("mask"), MASCARA_MAX);
        if (seq <= ultimaEntrada || mascara < 0) return null;
        ultimaEntrada = seq;
        return mapper.createObjectNode().put("t", "snes-entrada").put("n", seq).put("mask", mascara);
    }

    ObjectNode quadros(int vaga, JsonNode no, ObjectMapper mapper) {
        if (!iniciou || vaga != 0 || !no.isArray() || no.isEmpty() || no.size() > QUADROS_POR_LOTE) return null;
        ArrayNode validados = mapper.createArrayNode();
        int esperado = proximo;
        for (JsonNode q : no) {
            if (!q.isArray() || q.size() != 3 || inteiro(q.get(0), LIMITE_QUADROS) != esperado) return null;
            int a = inteiro(q.get(1), MASCARA_MAX), b = inteiro(q.get(2), MASCARA_MAX);
            if (a < 0 || b < 0) return null;
            validados.addArray().add(esperado++).add(a).add(b);
        }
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
