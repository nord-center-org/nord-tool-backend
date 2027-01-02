package br.com.nord_tool_backend.domain.games.telemetria;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GameTelemetriaRecebimentoTest {
    private static final class Relogio extends Clock {
        private long ms;
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(ms); }
        void avancar(long milissegundos) { ms += milissegundos; }
    }
    private final Relogio relogio = new Relogio();
    private final GameTelemetriaAgregados agregado = new GameTelemetriaAgregados();
    private final GameTelemetriaRecebimento entrada = new GameTelemetriaRecebimento(relogio, agregado);
    private final GameTelemetriaAgregados.Relato relato =
            new GameTelemetriaAgregados.Relato("kart", "1", "celular", 60, 30, 1500, 1, 0);

    @Test void exigeContaAutenticadaConsentimentoEUuid() {
        assertEquals(GameTelemetriaRecebimento.Resultado.RECUSADO, entrada.receber(0, true, UUID.randomUUID(), relato));
        assertEquals(GameTelemetriaRecebimento.Resultado.RECUSADO, entrada.receber(1, false, UUID.randomUUID(), relato));
        assertEquals(GameTelemetriaRecebimento.Resultado.RECUSADO, entrada.receber(1, true, UUID.nameUUIDFromBytes(new byte[]{1}), relato));
        assertTrue(agregado.painel().isEmpty());
    }

    @Test void cincoContasDistintasNaoCincoRelatos() {
        for (int conta = 1; conta <= 4; conta++) {
            for (int rel = 0; rel < 3; rel++) {
                assertEquals(GameTelemetriaRecebimento.Resultado.ACEITO, entrada.receber(conta, true, UUID.randomUUID(), relato));
            }
        }
        assertTrue(agregado.painel().isEmpty());
        assertEquals(GameTelemetriaRecebimento.Resultado.ACEITO, entrada.receber(5, true, UUID.randomUUID(), relato));
        assertEquals(13, agregado.painel().getFirst().relatos());
    }

    @Test void dadosVolateisExpiramSemNovaEntrada() {
        for (int conta = 1; conta <= 5; conta++)
            assertEquals(GameTelemetriaRecebimento.Resultado.ACEITO, entrada.receber(conta, true, UUID.randomUUID(), relato));
        assertEquals(1, entrada.painel().size());
        relogio.avancar(86_400_000);
        assertTrue(entrada.painel().isEmpty());
    }

    @Test void idempotenciaCotaEExpiracao() {
        UUID id = UUID.randomUUID();
        assertEquals(GameTelemetriaRecebimento.Resultado.ACEITO, entrada.receber(1, true, id, relato));
        assertEquals(GameTelemetriaRecebimento.Resultado.REPETIDO, entrada.receber(1, true, id, relato));
        for (int i = 0; i < 2; i++) assertEquals(GameTelemetriaRecebimento.Resultado.ACEITO, entrada.receber(1, true, UUID.randomUUID(), relato));
        assertEquals(GameTelemetriaRecebimento.Resultado.LIMITE, entrada.receber(1, true, UUID.randomUUID(), relato));
        relogio.avancar(3_600_000);
        assertEquals(GameTelemetriaRecebimento.Resultado.REPETIDO, entrada.receber(1, true, id, relato));
        assertEquals(GameTelemetriaRecebimento.Resultado.ACEITO, entrada.receber(1, true, UUID.randomUUID(), relato));
        relogio.avancar(86_400_000);
        assertEquals(GameTelemetriaRecebimento.Resultado.ACEITO, entrada.receber(1, true, id, relato));
        assertTrue(agregado.painel().isEmpty());
    }
}
