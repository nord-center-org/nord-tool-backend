package br.com.nord_tool_backend.form;

import java.util.UUID;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Relato manual, sem identificador de conta, aparelho ou versão arbitrária. */
public record GameTelemetriaForm(@NotNull UUID idEnvio, @NotNull Boolean consentimento,
        @NotNull @Pattern(regexp = "[a-z0-9-]{1,40}") String jogo,
        @NotNull @Pattern(regexp = "celular|tablet|computador") String tela,
        Integer fpsMediana, Integer fpsPior5, Integer cargaMsMediana,
        @NotNull Integer partidas, @NotNull Integer quedas) {}
