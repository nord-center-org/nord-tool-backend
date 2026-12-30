package br.com.nord_tool_backend.service.impl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import java.util.Set;

/** O servidor da sala autentica a vaga e aceita somente a intenção de controle.
 * O cliente nunca informa posição, dano, velocidade, saldo ou identidade de outro jogador. */
final class GameSalaEntradaWilddraw {
    private static final Set<String> DIRECOES = Set.of("cima", "baixo", "esquerda", "direita");
    private static final Set<String> CAMPOS = Set.of("x", "a", "b", "p", "eixoX", "eixoY");

    private GameSalaEntradaWilddraw() { }

    static boolean numeroSequencia(JsonNode n) {
        return n != null && n.isIntegralNumber() && n.canConvertToInt() && n.intValue() >= 0;
    }

    /** Formato legado sem sequência continua compatível; dentro da nova conexão não regressa. */
    static ObjectNode normalizar(JsonNode d, ObjectMapper mapper) {
        if (d == null || !d.isObject() || !d.has("x") || !d.path("a").isBoolean()
                || !d.path("b").isBoolean() || !d.path("p").isBoolean()) return null;
        var campos = d.propertyNames().iterator();
        while (campos.hasNext()) if (!CAMPOS.contains(campos.next())) return null;
        JsonNode x = d.path("x");
        if (!x.isNull() && (!x.isTextual() || !DIRECOES.contains(x.textValue()))) return null;
        boolean eixos = d.has("eixoX");
        if (eixos != d.has("eixoY")) return null;
        double dx = 0, dy = 0;
        if (eixos) {
            JsonNode ex = d.path("eixoX"), ey = d.path("eixoY");
            if (!ex.isNumber() || !ey.isNumber()) return null;
            dx = ex.doubleValue(); dy = ey.doubleValue();
            if (!Double.isFinite(dx) || !Double.isFinite(dy) || Math.abs(dx) > 1 || Math.abs(dy) > 1) return null;
            double comprimento = Math.hypot(dx, dy);
            if (comprimento > 1) { dx /= comprimento; dy /= comprimento; }
            // Sem direção ativa: não reaproveita o eixo residual do controle.
            if (x.isNull()) { dx = 0; dy = 0; }
        }
        ObjectNode resultado = mapper.createObjectNode();
        if (x.isNull()) resultado.putNull("x"); else resultado.put("x", x.textValue());
        // A pausa é exclusivamente local no Wilddraw; a simulação de outros jogadores não é pausada.
        resultado.put("a", d.path("a").booleanValue()).put("b", d.path("b").booleanValue()).put("p", false);
        if (eixos) resultado.put("eixoX", dx).put("eixoY", dy);
        return resultado;
    }
}
