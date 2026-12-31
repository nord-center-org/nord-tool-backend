package br.com.nord_tool_backend.dto;

/** Contrato de sessão v1. A autoridade descrita é a que existe hoje, não uma promessa de simulação remota. */
public record GameSalaContratoDto(int versao, String protocolo, String autoridade, int vagas, int espectadores) {
}
