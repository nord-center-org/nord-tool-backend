package br.com.nord_tool_backend.dto;

/** Apenas agregados publicados, nunca relatos isolados. */
public record GameTelemetriaDto(String jogo, String tela, int relatos, Integer mediaFpsMedianas,
        Integer mediaFpsPior5, Integer mediaCargasMedianasMs, long partidas, long quedas) {}
