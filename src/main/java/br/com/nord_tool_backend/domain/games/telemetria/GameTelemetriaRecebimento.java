package br.com.nord_tool_backend.domain.games.telemetria;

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
 * Guarda volátil de entrada E339. O serviço deve
 * obter conta da autenticação, nunca do corpo, e confirmar consentimento
 * explícito para o envio. Não armazena titular, IP, sala ou IDs persistentes. Expira agregados
 * no primeiro acesso após 24 horas; reinício também descarta tudo.
 */
public final class GameTelemetriaRecebimento {
    public enum Resultado { ACEITO, REPETIDO, RECUSADO, LIMITE }

    private static final int MAX_CONTAS = 10_000;
    private static final int MAX_IDS = 50_000;
    private static final int MAX_POR_HORA = 3;
    private static final long HORA = Duration.ofHours(1).toMillis();
    private static final long DIA = Duration.ofDays(1).toMillis();

    private record Cota(long inicio, int recebidos) {}
    private record ChaveEnvio(String marca, UUID id) {}

    private static final SecureRandom GERADOR_CHAVE = new SecureRandom();
    private final Clock clock;
    private final byte[] chave = new byte[32];
    private final Map<String, Cota> cotas = new HashMap<>();
    private final Map<ChaveEnvio, Long> enviados = new LinkedHashMap<>();
    private final GameTelemetriaAgregados agregados;
    private long inicioJanela;

    public GameTelemetriaRecebimento(Clock clock, GameTelemetriaAgregados agregados) {
        this.clock = clock;
        this.agregados = agregados;
        this.inicioJanela = clock.millis();
        GERADOR_CHAVE.nextBytes(chave);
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

    private void expirarAgregado(long agora) {
        if (agora >= inicioJanela + DIA) {
            agregados.limpar();
            inicioJanela = agora;
        }
    }

    public synchronized java.util.List<GameTelemetriaAgregados.Linha> painel() {
        expirarAgregado(clock.millis());
        return agregados.painel();
    }

    /** Retentativas do mesmo UUID não duplicam relatos; novas IDs não contornam a cota. */
    public synchronized Resultado receber(long contaAutenticada, boolean consentimentoExplicito,
                                    UUID idEnvio, GameTelemetriaAgregados.Relato relato) {
        if (contaAutenticada <= 0 || !consentimentoExplicito || idEnvio == null
                || idEnvio.version() != 4 || idEnvio.variant() != 2 || !GameTelemetriaAgregados.valido(relato)) {
            return Resultado.RECUSADO;
        }
        long agora = clock.millis();
        expirarAgregado(agora);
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
