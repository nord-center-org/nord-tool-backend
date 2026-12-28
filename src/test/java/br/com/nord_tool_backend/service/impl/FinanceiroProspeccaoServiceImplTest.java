package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.FinanceiroPerfilInvestidorDto;
import br.com.nord_tool_backend.dto.FinanceiroProspeccaoDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.service.FinanceiroPerfilInvestidorService;
import br.com.nord_tool_backend.service.investimento.prospeccao.BancoCentralSgsProvider;
import br.com.nord_tool_backend.service.investimento.prospeccao.IndicadoresMercado;
import br.com.nord_tool_backend.service.investimento.prospeccao.SimuladorProspeccao;
import br.com.nord_tool_backend.service.investimento.prospeccao.TesouroDiretoProvider;
import br.com.nord_tool_backend.service.investimento.prospeccao.TituloTesouro;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** SPEC-39 E11. Taxas e indicadores fictícios; os provedores são simulados, sem internet. */
class FinanceiroProspeccaoServiceImplTest {

    private static final LocalDate HOJE = LocalDate.of(2026, 12, 28);
    private static final IndicadoresMercado IND = new IndicadoresMercado(new BigDecimal("15.00"), HOJE, new BigDecimal("14.90"), HOJE,
            new BigDecimal("4.50"), HOJE);
    private static final List<TituloTesouro> TITULOS = List.of(
            new TituloTesouro("Tesouro Selic 2029", "SELIC", LocalDate.of(2029, 3, 1), new BigDecimal("0.05")),
            new TituloTesouro("Tesouro Selic 2031", "SELIC", LocalDate.of(2031, 3, 1), new BigDecimal("0.10")),
            new TituloTesouro("Tesouro IPCA+ 2029", "IPCA", LocalDate.of(2029, 5, 15), new BigDecimal("7.50")),
            new TituloTesouro("Tesouro Prefixado 2029", "PREFIXADO", LocalDate.of(2029, 1, 1), new BigDecimal("13.50")));

    private static FinanceiroProspeccaoDto.Opcao opcao(List<FinanceiroProspeccaoDto.Opcao> l, String classe) {
        return l.stream().filter(o -> o.getNmClasse().equals(classe)).findFirst().orElseThrow();
    }

    @Test
    void simulaLiquidoComCustodiaEIrRegressivoEOrdenaPeloLiquido() {
        List<FinanceiroProspeccaoDto.Opcao> l = SimuladorProspeccao.simular(new BigDecimal("10000"), 2, IND, TITULOS,
                BigDecimal.valueOf(100), BigDecimal.valueOf(90), HOJE);

        FinanceiroProspeccaoDto.Opcao selic = opcao(l, "Tesouro Selic");
        assertEquals("Tesouro Selic 2029", selic.getNmOpcao()); // o vencimento mais próximo depois de 2 anos
        assertEquals("Selic + 0,05%", selic.getDsTaxa());
        assertEquals(new BigDecimal("13236.50"), selic.getVlFinalBruto());
        assertEquals(new BigDecimal("52.89"), selic.getVlCustodia());
        assertEquals(new BigDecimal("477.54"), selic.getVlImposto());
        assertEquals(new BigDecimal("12706.07"), selic.getVlFinalLiquido());
        assertEquals(new BigDecimal("12183.89"), opcao(l, "Tesouro IPCA+").getVlFinalLiquido());
        assertEquals(new BigDecimal("12406.16"), opcao(l, "Tesouro Prefixado").getVlFinalLiquido());
        assertEquals(new BigDecimal("12721.71"), opcao(l, "CDB com liquidez diária").getVlFinalLiquido());
        FinanceiroProspeccaoDto.Opcao lci = opcao(l, "LCI e LCA");
        assertEquals(new BigDecimal("12861.83"), lci.getVlFinalLiquido());
        assertEquals(new BigDecimal("0.00"), lci.getVlImposto());

        assertEquals(List.of("LCI e LCA", "CDB com liquidez diária", "Tesouro Selic", "Tesouro Prefixado", "Tesouro IPCA+", "Fundos imobiliários", "Ações"),
                l.stream().map(FinanceiroProspeccaoDto.Opcao::getNmClasse).toList());
        assertNull(opcao(l, "Ações").getVlFinalLiquido());
    }

    @Test
    void irRegressivoPorPrazo() {
        assertEquals(new BigDecimal("0.225"), aliquota(180));
        assertEquals(new BigDecimal("0.20"), aliquota(360));
        assertEquals(new BigDecimal("0.175"), aliquota(365));
        assertEquals(new BigDecimal("0.15"), aliquota(721));
        assertEquals(new BigDecimal("11222.64"), opcao(SimuladorProspeccao.simular(new BigDecimal("10000"), 1, IND, TITULOS,
                BigDecimal.valueOf(100), BigDecimal.valueOf(90), HOJE), "Tesouro Selic").getVlFinalLiquido());
    }

    private static BigDecimal aliquota(long dias) {
        return SimuladorProspeccao.aliquotaIr(dias);
    }

    @Test
    void filtraPeloPerfilELiquidezEValida() {
        FinanceiroPerfilInvestidorService perfis = mock(FinanceiroPerfilInvestidorService.class);
        FinanceiroPerfilInvestidorDto conservador = new FinanceiroPerfilInvestidorDto("CONSERVADOR", 3, Map.of(), "DIARIA", false, null, "",
                List.of("Tesouro Selic", "CDB com liquidez diária", "LCI e LCA"), "aviso");
        when(perfis.obter()).thenReturn(Optional.of(conservador));
        BancoCentralSgsProvider bc = mock(BancoCentralSgsProvider.class);
        TesouroDiretoProvider td = mock(TesouroDiretoProvider.class);
        when(bc.indicadores()).thenReturn(IND);
        when(td.titulos()).thenReturn(TITULOS);
        FinanceiroProspeccaoServiceImpl s = new FinanceiroProspeccaoServiceImpl(bc, td, perfis, Clock.fixed(Instant.parse("2026-12-28T12:00:00Z"), ZoneId.of("UTC")));

        FinanceiroProspeccaoDto d = s.prospectar(null, null, null, null);
        assertEquals("CONSERVADOR", d.getCdPerfil());
        assertEquals(List.of("CDB com liquidez diária", "Tesouro Selic"), d.getOpcoes().stream().map(FinanceiroProspeccaoDto.Opcao::getNmClasse).toList());
        assertEquals(5, d.getQtForaDoPerfil());
        assertTrue(d.getDsAviso().contains("Não é recomendação"));
        s.prospectar(new BigDecimal("5000"), 5, null, null);
        verify(bc, times(1)).indicadores(); // cache de 6 horas

        assertThrows(EntradaInvalidaException.class, () -> s.prospectar(new BigDecimal("50"), 3, null, null));
        assertThrows(EntradaInvalidaException.class, () -> s.prospectar(null, 31, null, null));
        assertThrows(EntradaInvalidaException.class, () -> s.prospectar(null, 3, new BigDecimal("200"), null));
    }

    @Test
    void bancoCentralLeAsTresSeriesEFalhaViraNulo() {
        RestTemplate http = new RestTemplate();
        MockRestServiceServer srv = MockRestServiceServer.bindTo(http).build();
        srv.expect(requestTo("https://bc.test/bcdata.sgs.432/dados/ultimos/1?formato=json"))
                .andRespond(withSuccess("[{\"data\":\"27/12/2026\",\"valor\":\"15.00\"}]", MediaType.APPLICATION_JSON));
        srv.expect(requestTo("https://bc.test/bcdata.sgs.4389/dados/ultimos/1?formato=json"))
                .andRespond(withSuccess("[{\"data\":\"26/12/2026\",\"valor\":\"14.90\"}]", MediaType.APPLICATION_JSON));
        srv.expect(requestTo("https://bc.test/bcdata.sgs.13522/dados/ultimos/1?formato=json")).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        IndicadoresMercado i = new BancoCentralSgsProvider(http, "https://bc.test/").indicadores();
        assertEquals(new BigDecimal("15.00"), i.selic());
        assertEquals(LocalDate.of(2026, 12, 26), i.dataCdi());
        assertNull(i.ipca12m());
        srv.verify();
    }

    @Test
    void tesouroLeOsTitulosEPulaOsDeRendaESemestrais() {
        RestTemplate http = new RestTemplate();
        MockRestServiceServer srv = MockRestServiceServer.bindTo(http).build();
        srv.expect(ExpectedCount.once(), requestTo("https://td.test/titulos.json")).andRespond(withSuccess("""
                {"response":{"TrsrBdTradgList":[
                  {"TrsrBd":{"nm":"Tesouro Selic 2029","mtrtyDt":"2029-03-01T00:00:00","anulInvstmtRate":0.06}},
                  {"TrsrBd":{"nm":"Tesouro IPCA+ 2035","mtrtyDt":"2035-05-15T00:00:00","anulInvstmtRate":7.4}},
                  {"TrsrBd":{"nm":"Tesouro IPCA+ com Juros Semestrais 2040","mtrtyDt":"2040-08-15T00:00:00","anulInvstmtRate":7.2}},
                  {"TrsrBd":{"nm":"Tesouro Renda+ Aposentadoria Extra 2049","mtrtyDt":"2049-01-15T00:00:00","anulInvstmtRate":7.1}},
                  {"TrsrBd":{"nm":"Tesouro Prefixado 2029","mtrtyDt":"2029-01-01T00:00:00","anulInvstmtRate":0}}
                ]}}""", MediaType.APPLICATION_JSON));
        List<TituloTesouro> t = new TesouroDiretoProvider(http, "https://td.test/titulos.json").titulos();
        assertEquals(List.of("Tesouro Selic 2029", "Tesouro IPCA+ 2035"), t.stream().map(TituloTesouro::nome).toList());
        assertEquals(new BigDecimal("7.4"), t.get(1).taxaAnual());
        srv.verify();
    }
}
