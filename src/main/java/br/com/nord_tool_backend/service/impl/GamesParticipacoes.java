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
 * A denúncia só é aceita entre pessoas que o servidor viu na mesma sala, inclusive logo depois da partida.
 */
@Component
@RequiredArgsConstructor
public class GamesParticipacoes {
    static final Duration JANELA = Duration.ofHours(6);
    private final Map<String, Map<Long, Instant>> porSala = new HashMap<>();
    private final Clock clock;

    public synchronized void registrar(String local, String sala, Long usuario) {
        if (usuario == null || sala == null) return;
        Instant agora = clock.instant();
        porSala.values().forEach(pessoas -> pessoas.values().removeIf(quando -> quando.plus(JANELA).isBefore(agora)));
        porSala.values().removeIf(Map::isEmpty);
        porSala.computeIfAbsent(local + ":" + sala, k -> new HashMap<>()).put(usuario, agora);
    }

    public synchronized boolean juntos(String local, String sala, Long uma, Long outra) {
        Map<Long, Instant> pessoas = sala == null ? null : porSala.get(local + ":" + sala);
        if (pessoas == null) return false;
        Instant limite = clock.instant().minus(JANELA);
        return recente(pessoas.get(uma), limite) && recente(pessoas.get(outra), limite);
    }

    private static boolean recente(Instant quando, Instant limite) {
        return quando != null && !quando.isBefore(limite);
    }
}
