package br.com.nord_tool_backend.dto;

import java.util.List;

/** Progresso informativo global, reconstruído a partir dos resultados persistidos. */
public record GameProgressoDto(long xp, long nivel, long xpNoNivel, long xpProximoNivel,
                              GameTotaisDto totais, List<GameConquistaDto> conquistas) {
}