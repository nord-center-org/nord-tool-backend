package br.com.nord_tool_backend.domain.games.telemetria;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GameTelemetriaAgregadosTest {
    private final GameTelemetriaAgregados a = new GameTelemetriaAgregados();
    private int contador;
    private boolean incluir(GameTelemetriaAgregados.Relato r, boolean consentimento) {
        return a.incluir(r, consentimento, String.format("%064x", ++contador));
    }

    private GameTelemetriaAgregados.Relato relato(String jogo, String versao, String tela, int fps, int pior, int partidas, int quedas) {
        return new GameTelemetriaAgregados.Relato(jogo, versao, tela, fps, pior, 1500, partidas, quedas);
    }

    @Test void consentimentoObrigatorioEChavesRestritas() {
        assertFalse(incluir(relato("kart", "1", "celular", 60, 30, 1, 0), false));
        assertFalse(incluir(relato("NOME_PESSOA", "1", "celular", 60, 30, 1, 0), true));
        assertFalse(incluir(relato("kart", "email", "celular", 60, 30, 1, 0), true));
        assertFalse(incluir(relato("kart", "1", "ip", 60, 30, 1, 0), true));
        assertFalse(incluir(relato("kart", "1", "celular", 60, 70, 1, 0), true));
        assertFalse(incluir(relato("kart", "1", "celular", 60, 30, 1, 2), true));
        assertFalse(incluir(relato("kart", "1", "celular", -1, 0, 1, 0), true));
        assertTrue(a.painel().isEmpty());
    }

    @Test void painelAgregaSemExporRelatoIndividual() {
        String sha = "0123456789abcdef0123456789abcdef01234567";
        for (int i = 0; i < 4; i++) assertTrue(incluir(relato("kart", sha, "celular", 50, 25, 2, 1), true));
        assertTrue(a.painel().isEmpty());
        assertTrue(incluir(relato("kart", sha, "celular", 60, 30, 3, 0), true));
        assertTrue(incluir(relato("truco", sha, "celular", 30, 20, 1, 0), true));
        var linha = a.painel().getFirst();
        assertEquals(5, linha.relatos());
        assertEquals(52, linha.mediaFpsMedianas());
        assertEquals(26, linha.mediaFpsPior5());
        assertEquals(1500, linha.mediaCargasMedianasMs());
        assertEquals(11, linha.partidas());
        assertEquals(4, linha.quedas());
        assertEquals(1, a.painel().size());
        a.limpar();
        assertTrue(a.painel().isEmpty());
    }

    @Test void informacoesDeUmUnicoRelatoNaoAparecemPorDiferenca() {
        var r = relato("kart", "1", "celular", 50, 25, 2, 1);
        for (int i = 0; i < 5; i++) assertTrue(incluir(r, true));
        var anterior = a.painel();
        for (int i = 0; i < 4; i++) assertTrue(incluir(relato("kart", "1", "celular", 80, 40, 1, 0), true));
        assertEquals(anterior, a.painel());
        assertTrue(incluir(r, true));
        assertEquals(10, a.painel().getFirst().relatos());
        assertEquals(62, a.painel().getFirst().mediaFpsMedianas());
    }

    @Test void colunasOpcionaisExigemCincoContasQueRealmenteMediram() {
        var completo = relato("kart", "1", "celular", 60, 30, 1, 0);
        var somenteContadores = new GameTelemetriaAgregados.Relato("kart", "1", "celular",
                null, null, null, 1, 0);
        assertTrue(incluir(completo, true));
        for (int i = 0; i < 4; i++) assertTrue(incluir(somenteContadores, true));
        var primeira = a.painel().getFirst();
        assertEquals(5, primeira.relatos());
        assertNull(primeira.mediaFpsMedianas());
        assertNull(primeira.mediaFpsPior5());
        assertNull(primeira.mediaCargasMedianasMs());
        for (int i = 0; i < 5; i++) assertTrue(incluir(completo, true));
        assertEquals(60, a.painel().getFirst().mediaFpsMedianas());
        assertEquals(1500, a.painel().getFirst().mediaCargasMedianasMs());
        assertTrue(incluir(relato("kart", "1", "celular", 300, 300, 1, 0), true));
        for (int i = 0; i < 4; i++) assertTrue(incluir(somenteContadores, true));
        assertEquals(60, a.painel().getFirst().mediaFpsMedianas());
    }

    @Test void limitaChavesERejeitaVazio() {
        for (int i = 0; i < 198; i++) assertTrue(incluir(relato("kart", String.valueOf(i), "celular", 60, 20, 1, 0), true));
        assertFalse(incluir(relato("truco", "199", "tablet", 60, 20, 1, 0), true));
        assertFalse(incluir(new GameTelemetriaAgregados.Relato("kart", "1", "celular", null, null, null, 0, 0), true));
        assertTrue(incluir(relato("kart", "1", "celular", 60, 20, 1, 0), true));
    }
}
