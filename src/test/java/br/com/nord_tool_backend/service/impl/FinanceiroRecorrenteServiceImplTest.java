package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.FinanceiroFiltro;
import br.com.nord_tool_backend.repository.FinanceiroProjecaoRepository;
import br.com.nord_tool_backend.repository.FinanceiroRepository;
import br.com.nord_tool_backend.service.AutorizacaoService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import br.com.nord_tool_backend.domain.FinanceiroLancamento;
import br.com.nord_tool_backend.domain.FinanceiroRecorrencia;
import br.com.nord_tool_backend.dto.FinanceiroRecorrenteSugeridoDto;
import java.math.BigDecimal;
import java.util.ArrayList;
import static org.junit.jupiter.api.Assertions.assertTrue;
import br.com.nord_tool_backend.service.financeiro.recorrencia.DetectorRecorrencia;

class FinanceiroRecorrenteServiceImplTest {

    @Test
    void olhaOsUltimosSeisMesesComOAtualNoFusoDeSaoPaulo() {
        FinanceiroRepository financeiro = mock(FinanceiroRepository.class);
        FinanceiroProjecaoRepository projecao = mock(FinanceiroProjecaoRepository.class);
        // 01/12/2026 01:00 UTC ainda é 30/11 em São Paulo
        Clock relogio = Clock.fixed(Instant.parse("2026-12-01T01:00:00Z"), ZoneId.of("UTC"));
        when(financeiro.listarLancamentos(org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        when(projecao.listarRecorrencias()).thenReturn(List.of());
        new FinanceiroRecorrenteServiceImpl(financeiro, projecao, relogio, mock(AutorizacaoService.class)).sugeridos(3L);
        ArgumentCaptor<FinanceiroFiltro> f = ArgumentCaptor.forClass(FinanceiroFiltro.class);
        verify(financeiro).listarLancamentos(f.capture());
        assertEquals(LocalDate.of(2026, 6, 1), f.getValue().getDe());
        assertEquals(LocalDate.of(2026, 11, 30), f.getValue().getAte());
        assertEquals(3L, f.getValue().getIdPessoa());
    }

    // ---------- DetectorRecorrencia (pela política de testes, fica no teste do ServiceImpl) ----------


    private static FinanceiroLancamento l(String data, String desc, String tipo, String valor, long cat) {
        FinanceiroLancamento x = new FinanceiroLancamento();
        x.setDtLancamento(LocalDate.parse(data));
        x.setDsLancamento(desc);
        x.setCdTipo(tipo);
        x.setVlLancamento(new BigDecimal(valor));
        x.setIdCategoria(cat);
        x.setIdPessoa(3L);
        return x;
    }

    private static List<FinanceiroLancamento> historico() {
        List<FinanceiroLancamento> h = new ArrayList<>();
        String[] meses = {"2026-09", "2026-10", "2026-11", "2026-12"};
        for (String m : meses) {
            h.add(l(m + "-05", "CRED SALARIO EMPRESA FICTICIA", "ENTRADA", "5000.00", 1));
            h.add(l(m + "-10", "ALUGUEL APTO TESTE " + m, "SAIDA", "1500.00", 2));
            h.add(l(m + "-15", "STREAMING EXEMPLO", "SAIDA", "39.90", 3));
        }
        h.add(l("2026-09-20", "LUZ EXEMPLO", "SAIDA", "120.00", 4));
        h.add(l("2026-10-20", "LUZ EXEMPLO", "SAIDA", "180.00", 4));
        h.add(l("2026-11-20", "LUZ EXEMPLO", "SAIDA", "150.00", 4));
        h.add(l("2026-12-03", "MERCADO EXEMPLO", "SAIDA", "80.00", 5));
        return h;
    }

    @Test
    void achaSalarioAluguelEAssinaturaSeparandoEntradaESaida() {
        List<FinanceiroRecorrenteSugeridoDto> s = DetectorRecorrencia.sugestoes(historico(), List.of());
        assertEquals(3, s.size());
        assertEquals("ENTRADA", s.get(0).getCdTipo());
        assertEquals(new BigDecimal("5000.00"), s.get(0).getVlSugerido());
        assertEquals(5, s.get(0).getNrDia());
        assertEquals(4, s.get(0).getQtMeses());
        assertTrue(s.stream().anyMatch(x -> x.getDsPadrao().equals("aluguel apto teste")));
        // a conta de luz varia mais de 10%: não é fixa
        assertTrue(s.stream().noneMatch(x -> x.getDsPadrao().startsWith("luz")));
    }

    @Test
    void naoSugereOQueJaERecorrencia() {
        FinanceiroRecorrencia r = new FinanceiroRecorrencia();
        r.setCdTipo("SAIDA");
        r.setIdCategoria(2L);
        r.setVlRecorrencia(new BigDecimal("1480.00"));
        r.setInAtivo(true);
        List<FinanceiroRecorrenteSugeridoDto> s = DetectorRecorrencia.sugestoes(historico(), List.of(r));
        assertEquals(2, s.size());
        assertTrue(s.stream().noneMatch(x -> x.getDsPadrao().startsWith("aluguel")));
    }
}
