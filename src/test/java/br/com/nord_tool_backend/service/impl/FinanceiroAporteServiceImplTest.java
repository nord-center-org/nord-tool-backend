package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.FinanceiroAporteDto;
import br.com.nord_tool_backend.dto.FinanceiroAtivoDto;
import br.com.nord_tool_backend.dto.FinanceiroInvestimentoDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.service.CotacaoService;
import br.com.nord_tool_backend.service.FinanceiroInvestimentoService;
import br.com.nord_tool_backend.service.investimento.MelhorAporte;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** SPEC-39 E12. Carteira, cotações e proventos fictícios. */
class FinanceiroAporteServiceImplTest {

    private static final LocalDate HOJE = LocalDate.of(2026, 12, 28);

    private static FinanceiroAtivoDto ativo(String ticker, int cotas, String preco, String... proventos12m) {
        FinanceiroAtivoDto a = new FinanceiroAtivoDto();
        a.setCdTicker(ticker);
        a.setNmAtivo("Fundo " + ticker);
        a.setQtCotas(cotas);
        a.setVlCotacao(preco == null ? null : new BigDecimal(preco));
        a.setDhCotacao("28/12/2026 14:32");
        List<FinanceiroAtivoDto.Provento> p = new java.util.ArrayList<>();
        for (int i = 0; i < proventos12m.length; i++) {
            p.add(new FinanceiroAtivoDto.Provento(null, HOJE.minusMonths(i + 1), HOJE.minusMonths(i + 1).plusDays(10),
                    new BigDecimal(proventos12m[i]), cotas, BigDecimal.ZERO, true, "BRAPI"));
        }
        p.add(new FinanceiroAtivoDto.Provento(null, HOJE.minusMonths(13), HOJE.minusMonths(13), new BigDecimal("99"), cotas, BigDecimal.ZERO, true, "BRAPI"));
        a.setProventos(p);
        return a;
    }

    @Test
    void destacaQuemEstaLongeDoAlvoBaratoERendendo() {
        // AAAA11: 10 cotas x 100 = 1000 (25%), alvo 50, preço 10% abaixo da média, 12 de proventos (12%)
        // BBBB11: 30 cotas x 100 = 3000 (75%), alvo 50, preço na média, sem proventos
        List<FinanceiroAtivoDto> carteira = List.of(ativo("AAAA11", 10, "100", "6", "6"), ativo("BBBB11", 30, "100"));
        FinanceiroAporteDto d = MelhorAporte.calcular(carteira, Map.of("AAAA11", new BigDecimal("50"), "BBBB11", new BigDecimal("50")),
                Map.of("AAAA11", new BigDecimal("111.1111"), "BBBB11", new BigDecimal("100")), new int[] {50, 30, 20}, HOJE);

        assertEquals("AAAA11", d.getCdDestaque());
        FinanceiroAporteDto.Ativo a = d.getAtivos().get(0);
        assertEquals(new BigDecimal("25.00"), a.getPcAtual());
        assertEquals(new BigDecimal("50.00"), a.getPcAlvo());
        assertEquals(50, a.getNrNotaAlocacao());
        assertEquals(new BigDecimal("10.0"), a.getPcDesconto());
        assertEquals(50, a.getNrNotaDesconto());
        assertEquals(new BigDecimal("12.0"), a.getPcDividendYield());
        assertEquals(100, a.getNrNotaDividendos());
        assertEquals(60, a.getNrNota()); // (50*50 + 30*50 + 20*100) / 100
        assertEquals("Está 25 pp abaixo do alvo, custa 10% abaixo da média de 52 semanas, rendeu 12% em proventos em 12 meses.", a.getDsPorque());

        FinanceiroAporteDto.Ativo b = d.getAtivos().get(1);
        assertEquals(0, b.getNrNota());
        assertTrue(b.getDsPorque().startsWith("Está 25 pp acima do alvo"));
        assertTrue(d.getDsAviso().contains("não compra nem vende"));
    }

    @Test
    void semAlvoDivideIgualESemMediaDescontoEhZero() {
        FinanceiroAporteDto d = MelhorAporte.calcular(List.of(ativo("AAAA11", 10, "100"), ativo("BBBB11", 10, "100"), ativo("CCCC11", 5, null)),
                Map.of(), Map.of(), new int[] {50, 30, 20}, HOJE);
        assertTrue(d.isAlvoPadrao());
        assertEquals(2, d.getAtivos().size()); // sem cotação fica de fora
        assertEquals(new BigDecimal("50.00"), d.getAtivos().get(0).getPcAlvo());
        assertNull(d.getAtivos().get(0).getPcDesconto());
        assertTrue(d.getAtivos().get(0).getDsPorque().contains("sem média de 52 semanas"));
        assertNull(MelhorAporte.calcular(List.of(), Map.of(), Map.of(), new int[] {1, 1, 1}, HOJE).getCdDestaque());
    }

    @Test
    void ativoSemCotasMasComAlvoEntraComNotaCheiaDeAlocacao() {
        FinanceiroAporteDto d = MelhorAporte.calcular(List.of(ativo("AAAA11", 10, "100"), ativo("NOVO11", 0, "50")),
                Map.of("AAAA11", new BigDecimal("70"), "NOVO11", new BigDecimal("30")), Map.of(), new int[] {100, 0, 0}, HOJE);
        assertEquals("NOVO11", d.getCdDestaque());
        assertEquals(100, d.getAtivos().get(0).getNrNota());
    }

    @Test
    void leAlvosEPesosERecusaFormatoErrado() {
        assertEquals(Map.of("HGLG11", new BigDecimal("30"), "MXRF11", new BigDecimal("20.5")),
                FinanceiroAporteServiceImpl.alvos("hglg11:30, MXRF11:20.5"));
        assertTrue(FinanceiroAporteServiceImpl.alvos(" ").isEmpty());
        assertThrows(EntradaInvalidaException.class, () -> FinanceiroAporteServiceImpl.alvos("HGLG11=30"));
        assertThrows(EntradaInvalidaException.class, () -> FinanceiroAporteServiceImpl.alvos("HGLG11:120"));
        assertArrayEquals(new int[] {50, 30, 20}, FinanceiroAporteServiceImpl.pesos(null));
        assertArrayEquals(new int[] {1, 0, 2}, FinanceiroAporteServiceImpl.pesos("1,0,2"));
        assertThrows(EntradaInvalidaException.class, () -> FinanceiroAporteServiceImpl.pesos("0,0,0"));
        assertThrows(EntradaInvalidaException.class, () -> FinanceiroAporteServiceImpl.pesos("50,50"));
    }

    @Test
    void aporteUsaACarteiraEAsMediasDoServicoDeCotacao() {
        FinanceiroInvestimentoService inv = mock(FinanceiroInvestimentoService.class);
        CotacaoService cot = mock(CotacaoService.class);
        FinanceiroInvestimentoDto carteira = new FinanceiroInvestimentoDto();
        carteira.setAtivos(List.of(ativo("AAAA11", 10, "90"), ativo("BBBB11", 10, "100")));
        when(inv.listar(3L)).thenReturn(carteira);
        when(cot.media52Semanas("AAAA11")).thenReturn(Optional.of(new BigDecimal("100")));
        when(cot.media52Semanas("BBBB11")).thenReturn(Optional.empty());
        Clock relogio = Clock.fixed(Instant.parse("2026-12-28T15:00:00Z"), ZoneId.of("UTC"));
        FinanceiroAporteDto d = new FinanceiroAporteServiceImpl(inv, cot, relogio).aporte(3L, null, null);
        assertEquals("AAAA11", d.getCdDestaque());
        assertEquals(new BigDecimal("10.0"), d.getAtivos().get(0).getPcDesconto());
    }
}
