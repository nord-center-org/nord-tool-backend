package br.com.nord_tool_backend.service.impl;

/** Marca o ritmo no servidor com tempo monotônico e sem acumular dívida após uma pausa. */
final class GameSalaSnesRelogio {
    private static final int MAX_RECUPERACAO = 4;
    private static final long SEGUNDO = 1_000_000_000L;
    private long proximo;
    private boolean ativo;

    int devidos(long agora, boolean pal) {
        long passo = SEGUNDO / (pal ? 50 : 60);
        if (!ativo) {
            ativo = true;
            proximo = agora;
        }
        long atraso = agora - proximo;
        if (atraso < 0) return 0;
        long devidos = atraso / passo + 1;
        int lote = (int) Math.min(MAX_RECUPERACAO, devidos);
        proximo = devidos > MAX_RECUPERACAO ? agora + passo : proximo + lote * passo;
        return lote;
    }

    void limpar() { ativo = false; }
}