package br.com.nord_tool_backend.domain;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.Instant;

/** Último sinal de um aparelho da pessoa (o Exe no Windows): fica só na memória do backend (SPEC-40 E014). */
@Getter
@AllArgsConstructor
public class PresencaComputador {
    private final String cdAparelho;
    private final String nmAparelho;
    private final String cdVersao;
    private final String cdPlataforma;
    private final Instant dhUltimaPresenca;
}
