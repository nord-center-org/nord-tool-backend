package br.com.nord_tool_backend.service.impl;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Guarda volátil de entrada E339, ainda sem rota HTTP. O chamador futuro deve
 * obter conta da autenticação, nunca do corpo, e confirmar consentimento
 * explícito para o envio. Não armazena titular, IP, sala ou IDs persistentes.
 */
final class GameTelemetriaRecebimento {
    enum Resultado { ACEITO, REPETIDO, RECUSADO, LIMITE }

    private static final int MAX_CONTAS = 10_000;
    private static final int MAX_IDS = 50_000;
    private static final int MAX_POR_HORA = 3;
    private static final long HORA = Duration.ofHours(1).toMillis();
    private static final long DIA = Duration.ofDays(1).toMillis();

    private record Cota(long inicio, int recebidos) {}
    private record ChaveEnvio(String marca, UUID id) {}

    private final Clock clock;
    private final byte[] chave = new byte[32];
    private final Map<String, Cota> cotas = new HashMap<>();
    private final Map<ChaveEnvio, Long> enviados = new LinkedHashMap<>();
    private final GameTelemetriaAgregados agregados;

    GameTelemetriaRecebimento(Clock clock, GameTelemetriaAgregados agregados) {
        this.clock = clock;
        this.agregados = agregados;
        new SecureRandom().nextBytes(chave);
    }

    private String marca(long contaAutenticada) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(chave, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(ByteBuffer.allocate(Long.BYTES).putLong(contaAutenticada).array()));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Não foi possível proteger a cota temporária", e);
        }
    }

    /**
     * O mesmo UUID permite retentar um relato durante a janela. IDs novas não
     * contornam a cota. Quando a memória está cheia, recusa em vez de remover
     * cotas ainda vigentes. Reinício zera ambos os mapas e o agregado volátil.
     */
    synchronized Resultado receber(long contaAutenticada, boolean consentimentoExplicito,
                                    UUID idEnvio, GameTelemetriaAgregados.Relato relato) {
        if (contaAutenticada <= 0 || !consentimentoExplicito || idEnvio == null
                || idEnvio.version() != 4 || idEnvio.variant() != 2 || !GameTelemetriaAgregados.valido(relato)) {
            return Resultado.RECUSADO;
        }
        long agora = clock.millis();
        cotas.entrySet().removeIf(e -> agora >= e.getValue().inicio() + HORA);
        enviados.entrySet().removeIf(e -> agora >= e.getValue() + DIA);
        String marca = marca(contaAutenticada);
        ChaveEnvio envio = new ChaveEnvio(marca, idEnvio);
        if (enviados.containsKey(envio)) return Resultado.REPETIDO;
        Cota cota = cotas.get(marca);
        if ((cota == null && cotas.size() >= MAX_CONTAS)
                || (cota != null && cota.recebidos() >= MAX_POR_HORA)
                || enviados.size() >= MAX_IDS) return Resultado.LIMITE;
        if (!agregados.incluir(relato, true, marca)) return Resultado.LIMITE;
        enviados.put(envio, agora);
        cotas.put(marca, cota == null ? new Cota(agora, 1) : new Cota(cota.inicio(), cota.recebidos() + 1));
        return Resultado.ACEITO;
    }
}
