package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.GameConquistaDto;
import br.com.nord_tool_backend.dto.GameProgressoDto;
import br.com.nord_tool_backend.dto.GameTotaisDto;

import java.util.List;

/** E083: XP de exibição, sem moeda, prêmio, compra ou vantagem competitiva. */
final class GameProgresso {

    private static final long MAX_XP = 9_007_199_254_740_991L;
    private static final long XP_PARTIDA = 10;
    private static final long XP_VITORIA = 25;
    private static final long XP_CONQUISTA = 20;
    private static final long XP_NIVEL = 100;

    private GameProgresso() {
    }

    static GameProgressoDto calcular(GameTotaisDto totais, List<GameConquistaDto> conquistas) {
        if (totais.getNrPartidas() < 0 || totais.getNrVitorias() < 0
                || totais.getNrVitorias() > totais.getNrPartidas()) {
            throw new IllegalStateException("Totais de Games inconsistentes");
        }
        long ganhas = conquistas.stream()
                .filter(c -> c.getDhCriacao() != null)
                .map(GameConquistaDto::getCdConquista)
                .distinct().count();
        long xp = Math.min(MAX_XP, multiplicar(totais.getNrPartidas(), XP_PARTIDA)
                + multiplicar(totais.getNrVitorias(), XP_VITORIA)
                + multiplicar(ganhas, XP_CONQUISTA));
        return new GameProgressoDto(xp, xp / XP_NIVEL + 1, xp % XP_NIVEL, XP_NIVEL,
                totais, List.copyOf(conquistas));
    }

    private static long multiplicar(long n, long peso) {
        return n > MAX_XP / peso ? MAX_XP : n * peso;
    }
}