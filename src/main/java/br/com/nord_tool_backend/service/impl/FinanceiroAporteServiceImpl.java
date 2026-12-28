package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.FinanceiroAporteDto;
import br.com.nord_tool_backend.dto.FinanceiroAtivoDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.service.CotacaoService;
import br.com.nord_tool_backend.service.FinanceiroAporteService;
import br.com.nord_tool_backend.service.FinanceiroInvestimentoService;
import br.com.nord_tool_backend.service.investimento.MelhorAporte;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class FinanceiroAporteServiceImpl implements FinanceiroAporteService {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final int[] PESOS_PADRAO = {50, 30, 20};
    private static final int MAX_ALVOS = 60;

    private final FinanceiroInvestimentoService investimentos;
    private final CotacaoService cotacoes;
    private final Clock clock;

    public FinanceiroAporteServiceImpl(FinanceiroInvestimentoService investimentos, CotacaoService cotacoes, Clock clock) {
        this.investimentos = investimentos;
        this.cotacoes = cotacoes;
        this.clock = clock;
    }

    @Override
    public FinanceiroAporteDto aporte(Long idPessoa, String alvos, String pesos) {
        Map<String, BigDecimal> mapaAlvos = alvos(alvos);
        int[] p = pesos(pesos);
        // listar já exige a leitura do financeiro e atualiza as cotações (com o cache curto do provedor)
        List<FinanceiroAtivoDto> carteira = investimentos.listar(idPessoa).getAtivos();
        Map<String, BigDecimal> medias = new HashMap<>();
        for (FinanceiroAtivoDto a : carteira) {
            if (a.getVlCotacao() != null) cotacoes.media52Semanas(a.getCdTicker()).ifPresent(m -> medias.put(a.getCdTicker(), m));
        }
        return MelhorAporte.calcular(carteira, mapaAlvos, medias, p, LocalDate.now(clock.withZone(FUSO)));
    }

    static Map<String, BigDecimal> alvos(String texto) {
        Map<String, BigDecimal> mapa = new HashMap<>();
        if (texto == null || texto.isBlank()) return mapa;
        String[] partes = texto.split(",");
        if (partes.length > MAX_ALVOS) throw invalido();
        for (String parte : partes) {
            String[] kv = parte.trim().split(":");
            if (kv.length != 2 || !kv[0].trim().matches("[A-Za-z0-9]{3,12}")) throw invalido();
            try {
                BigDecimal v = new BigDecimal(kv[1].trim());
                if (v.signum() < 0 || v.compareTo(BigDecimal.valueOf(100)) > 0) throw invalido();
                mapa.put(kv[0].trim().toUpperCase(Locale.ROOT), v);
            } catch (NumberFormatException e) {
                throw invalido();
            }
        }
        return mapa;
    }

    static int[] pesos(String texto) {
        if (texto == null || texto.isBlank()) return PESOS_PADRAO.clone();
        String[] partes = texto.split(",");
        if (partes.length != 3) throw new EntradaInvalidaException("Informe os três pesos: alocação, desconto e dividendos.");
        int[] p = new int[3];
        for (int i = 0; i < 3; i++) {
            try {
                p[i] = Integer.parseInt(partes[i].trim());
            } catch (NumberFormatException e) {
                throw new EntradaInvalidaException("Os pesos devem ser números inteiros de 0 a 100.");
            }
            if (p[i] < 0 || p[i] > 100) throw new EntradaInvalidaException("Os pesos devem ser números inteiros de 0 a 100.");
        }
        if (p[0] + p[1] + p[2] == 0) throw new EntradaInvalidaException("Pelo menos um peso precisa ser maior que zero.");
        return p;
    }

    private static EntradaInvalidaException invalido() {
        return new EntradaInvalidaException("Alvos inválidos. Use TICKER:percentual separados por vírgula (ex.: HGLG11:30,MXRF11:20).");
    }
}
