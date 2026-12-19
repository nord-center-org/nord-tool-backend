package br.com.nord_tool_backend.service.impl;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * SPEC-37 E04: quem foi admitido em cada sala (jogo ou voz) nas últimas horas, só em memória, como as próprias salas.
 * A denúncia só é aceita entre pessoas que o servidor viu na mesma sala, inclusive logo depois da partida. Um código
 * reaproveitado por outra sala começa um histórico novo: participantes de salas distintas nunca se misturam.
 */
@Component
@RequiredArgsConstructor
public class GamesParticipacoes {
    static final Duration JANELA = Duration.ofHours(6);
    private final Map<String, Historico> porSala = new HashMap<>();

    /** Participantes de uma sala; {@code instancia} é o próprio objeto da sala aberta, comparado por identidade. */
    private record Historico(Object instancia, Map<Long, Instant> pessoas) { }
    private final Clock clock;

    public synchronized void registrar(String local, String sala, Object instancia, Long usuario) {
        if (usuario == null || sala == null || instancia == null) return;
        Instant agora = clock.instant();
        porSala.values().forEach(h -> h.pessoas().values().removeIf(quando -> quando.plus(JANELA).isBefore(agora)));
        porSala.values().removeIf(h -> h.pessoas().isEmpty());
        Historico h = porSala.get(local + ":" + sala);
        if (h == null || h.instancia() != instancia) {
            h = new Historico(instancia, new HashMap<>());
            porSala.put(local + ":" + sala, h);
        }
        h.pessoas().put(usuario, agora);
    }

    public synchronized boolean juntos(String local, String sala, Long uma, Long outra) {
        Historico h = sala == null ? null : porSala.get(local + ":" + sala);
        if (h == null) return false;
        Instant limite = clock.instant().minus(JANELA);
        return recente(h.pessoas().get(uma), limite) && recente(h.pessoas().get(outra), limite);
    }

    private static boolean recente(Instant quando, Instant limite) {
        return quando != null && !quando.isBefore(limite);
    }
}
