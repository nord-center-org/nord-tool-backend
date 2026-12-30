package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.GameSalaPrivacidadeDto;
import br.com.nord_tool_backend.exception.ConflitoException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

/** Capacidade efêmera vinculada à instância de sala, nunca ao código de quatro letras.
 * É acessada exclusivamente sob o monitor do serviço de salas. */
final class GameSalaConvites {
    static final Duration VALIDADE = Duration.ofMinutes(10);
    private boolean privada;
    private String convite;
    private Instant expiraEm;

    boolean privada() { return privada; }

    GameSalaPrivacidadeDto visao(Instant agora) {
        boolean ativo = convite != null && agora.isBefore(expiraEm);
        return new GameSalaPrivacidadeDto(true, privada, ativo ? convite : null, ativo ? expiraEm.toString() : null);
    }

    GameSalaPrivacidadeDto alterar(boolean novo, Instant agora, SecureRandom aleatorio) {
        if (privada == novo) return visao(agora);
        privada = novo;
        convite = null;
        expiraEm = null;
        return privada ? renovar(agora, aleatorio) : visao(agora);
    }

    GameSalaPrivacidadeDto renovar(Instant agora, SecureRandom aleatorio) {
        if (!privada) throw new ConflitoException("Torne a sala privada antes de renovar o convite.");
        byte[] bytes = new byte[16];
        aleatorio.nextBytes(bytes);
        convite = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        expiraEm = agora.plus(VALIDADE);
        return visao(agora);
    }

    boolean permite(String recebido, Instant agora) {
        if (!privada) return true;
        return recebido != null && recebido.matches("^[A-Za-z0-9_-]{22}$")
                && convite != null && agora.isBefore(expiraEm)
                && MessageDigest.isEqual(convite.getBytes(StandardCharsets.US_ASCII), recebido.getBytes(StandardCharsets.US_ASCII));
    }
}
