package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.FinanceiroFiltro;
import br.com.nord_tool_backend.domain.FinanceiroLancamento;
import br.com.nord_tool_backend.domain.FinanceiroRecorrencia;
import br.com.nord_tool_backend.dto.FinanceiroAnaliseCategoriaDto;
import br.com.nord_tool_backend.dto.FinanceiroAnaliseDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.repository.FinanceiroProjecaoRepository;
import br.com.nord_tool_backend.repository.FinanceiroRepository;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.financeiro.analise.AnaliseFinanceira;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** SPEC-39 E09. Tudo fictício: categorias, valores e pessoa inventados no próprio teste. */
class FinanceiroAnaliseServiceImplTest {

    private static final YearMonth DEZEMBRO = YearMonth.of(2026, 12);
    private static final long MERCADO = 1L;
    private static final long MORADIA = 2L;
    private static final long LAZER = 3L;

    @Test
    void consultaOsSeisMesesAntesDaCompetenciaEFiltraRecorrenciasDaPessoa() {
        FinanceiroRepository financeiro = mock(FinanceiroRepository.class);
        FinanceiroProjecaoRepository projecao = mock(FinanceiroProjecaoRepository.class);
        when(financeiro.listarLancamentos(any())).thenReturn(historico());
        FinanceiroRecorrencia deOutra = recorrencia("ENTRADA", null, "9000");
        deOutra.setIdPessoa(8L);
        when(projecao.listarRecorrencias()).thenReturn(List.of(recorrencia("ENTRADA", null, "5000"), deOutra));

        FinanceiroAnaliseDto a = new FinanceiroAnaliseServiceImpl(financeiro, projecao, mock(AutorizacaoService.class)).analisar("2026-12", 3L, null);

        ArgumentCaptor<FinanceiroFiltro> f = ArgumentCaptor.forClass(FinanceiroFiltro.class);
        verify(financeiro).listarLancamentos(f.capture());
        assertEquals(LocalDate.of(2026, 6, 1), f.getValue().getDe());
        assertEquals(LocalDate.of(2026, 11, 30), f.getValue().getAte());
        assertEquals(3L, f.getValue().getIdPessoa());
        assertEquals(new BigDecimal("5000.00"), a.getVlEntradas());
        assertEquals(new BigDecimal("10"), a.getPcReserva());
    }

    @Test
    void recusaCompetenciaEReservaInvalidas() {
        FinanceiroAnaliseServiceImpl s = new FinanceiroAnaliseServiceImpl(mock(FinanceiroRepository.class),
                mock(FinanceiroProjecaoRepository.class), mock(AutorizacaoService.class));
        assertThrows(EntradaInvalidaException.class, () -> s.analisar("12/2026", null, null));
        assertThrows(EntradaInvalidaException.class, () -> s.analisar("2026-12", null, new BigDecimal("-1")));
        assertThrows(EntradaInvalidaException.class, () -> s.analisar("2026-12", null, new BigDecimal("95")));
    }

    // ---------- AnaliseFinanceira (pela política de testes, fica no teste do ServiceImpl) ----------

    @Test
    void mediasTendenciaForaDaCurvaESugeridoQuandoCabeNasEntradas() {
        FinanceiroAnaliseDto a = AnaliseFinanceira.analisar(DEZEMBRO, historico(),
                List.of(recorrencia("ENTRADA", null, "5000"), recorrencia("SAIDA", MORADIA, "2000")), BigDecimal.TEN);

        assertEquals(6, a.getQtMesesAnalisados());
        assertEquals("RECORRENCIAS", a.getCdOrigemEntradas());
        assertEquals(new BigDecimal("500.00"), a.getVlReserva());
        assertEquals(new BigDecimal("4500.00"), a.getVlLimite());
        assertEquals(new BigDecimal("3350.00"), a.getVlSomaMedianas());
        assertEquals(BigDecimal.ONE, a.getFatorAjuste());
        assertEquals(new BigDecimal("3350.00"), a.getVlSomaSugerido());

        FinanceiroAnaliseCategoriaDto mercado = categoria(a, MERCADO);
        assertEquals(new BigDecimal("1050.00"), mercado.getVlMediana6());
        assertEquals(new BigDecimal("1050.00"), mercado.getVlMedia6());
        assertEquals(new BigDecimal("1200.00"), mercado.getVlMedia3());
        assertEquals("SUBINDO", mercado.getCdTendencia());
        assertTrue(mercado.getMesesForaDaCurva().isEmpty());
        assertEquals(new BigDecimal("1050.00"), mercado.getVlSugerido());

        FinanceiroAnaliseCategoriaDto moradia = categoria(a, MORADIA);
        assertEquals("ESTAVEL", moradia.getCdTendencia());
        assertEquals(new BigDecimal("2000.00"), moradia.getVlProjetado());

        FinanceiroAnaliseCategoriaDto lazer = categoria(a, LAZER);
        assertEquals(new BigDecimal("300.00"), lazer.getVlMediana6());
        assertEquals(List.of("2026-11"), lazer.getMesesForaDaCurva());
        // maior primeiro
        assertEquals(MORADIA, a.getCategorias().get(0).getIdCategoria());
    }

    @Test
    void cortaSoAParteVariavelParaCaberNasEntradas() {
        FinanceiroAnaliseDto a = AnaliseFinanceira.analisar(DEZEMBRO, historico(),
                List.of(recorrencia("ENTRADA", null, "3000"), recorrencia("SAIDA", MORADIA, "2000")), BigDecimal.TEN);

        // limite 2700, fixo 2000, variável 1050 + 300 = 1350: fator 700 / 1350 = 0,5185
        assertEquals(new BigDecimal("2700.00"), a.getVlLimite());
        assertEquals(new BigDecimal("0.5185"), a.getFatorAjuste());
        assertEquals(new BigDecimal("544.42"), categoria(a, MERCADO).getVlSugerido());
        assertEquals(new BigDecimal("2000.00"), categoria(a, MORADIA).getVlSugerido());
        assertEquals(new BigDecimal("155.55"), categoria(a, LAZER).getVlSugerido());
        assertTrue(a.getVlSomaSugerido().compareTo(a.getVlLimite()) <= 0);
    }

    @Test
    void semEntradaFixaUsaAMedianaDasEntradasEIgnoraForaDaJanela() {
        List<FinanceiroLancamento> h = new ArrayList<>(historico());
        for (int m = 6; m <= 11; m++) h.add(l(2026, m, "ENTRADA", null, m == 11 ? "7000" : "4000"));
        h.add(l(2026, 12, "SAIDA", MERCADO, "99999")); // a própria competência
        h.add(l(2026, 5, "SAIDA", MERCADO, "99999")); // antes da janela

        FinanceiroAnaliseDto a = AnaliseFinanceira.analisar(DEZEMBRO, h, List.of(), new BigDecimal("20"));

        assertEquals("MEDIANA", a.getCdOrigemEntradas());
        assertEquals(new BigDecimal("4000.00"), a.getVlEntradas());
        assertEquals(new BigDecimal("800.00"), a.getVlReserva());
        assertEquals(new BigDecimal("1050.00"), categoria(a, MERCADO).getVlMediana6());
    }

    @Test
    void recorrenciaInativaOuForaDoPeriodoNaoConta() {
        FinanceiroRecorrencia inativa = recorrencia("ENTRADA", null, "1000");
        inativa.setInAtivo(false);
        FinanceiroRecorrencia acabou = recorrencia("ENTRADA", null, "1000");
        acabou.setDtFim(LocalDate.of(2026, 11, 30));
        FinanceiroRecorrencia comeca = recorrencia("ENTRADA", null, "1000");
        comeca.setDtInicio(LocalDate.of(2027, 1, 1));
        FinanceiroAnaliseDto a = AnaliseFinanceira.analisar(DEZEMBRO, historico(),
                List.of(inativa, acabou, comeca, recorrencia("ENTRADA", null, "6000")), BigDecimal.ZERO);
        assertEquals(new BigDecimal("6000.00"), a.getVlEntradas());
    }

    private static FinanceiroAnaliseCategoriaDto categoria(FinanceiroAnaliseDto a, long id) {
        return a.getCategorias().stream().filter(c -> c.getIdCategoria() == id).findFirst().orElseThrow();
    }

    /** Junho a novembro de 2026: mercado subindo, moradia fixa e um mês de lazer fora da curva. */
    private static List<FinanceiroLancamento> historico() {
        String[] mercado = {"800", "900", "1000", "1100", "1200", "1300"};
        List<FinanceiroLancamento> h = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            int mes = 6 + i;
            h.add(l(2026, mes, "SAIDA", MERCADO, mercado[i]));
            h.add(l(2026, mes, "SAIDA", MORADIA, "2000"));
            h.add(l(2026, mes, "SAIDA", LAZER, mes == 11 ? "1500" : "300"));
        }
        return h;
    }

    private static FinanceiroLancamento l(int ano, int mes, String tipo, Long categoria, String valor) {
        FinanceiroLancamento x = new FinanceiroLancamento();
        x.setDtLancamento(LocalDate.of(ano, mes, 10));
        x.setCdTipo(tipo);
        x.setIdCategoria(categoria);
        x.setNmCategoria(categoria == null ? null : "Categoria " + categoria);
        x.setVlLancamento(new BigDecimal(valor));
        x.setIdPessoa(3L);
        return x;
    }

    private static FinanceiroRecorrencia recorrencia(String tipo, Long categoria, String valor) {
        FinanceiroRecorrencia r = new FinanceiroRecorrencia();
        r.setCdTipo(tipo);
        r.setIdCategoria(categoria);
        r.setVlRecorrencia(new BigDecimal(valor));
        r.setIdPessoa(3L);
        r.setInAtivo(true);
        return r;
    }
}
