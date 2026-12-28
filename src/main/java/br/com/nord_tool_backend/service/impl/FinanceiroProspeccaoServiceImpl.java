package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.FinanceiroPerfilInvestidorDto;
import br.com.nord_tool_backend.dto.FinanceiroProspeccaoDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.service.FinanceiroPerfilInvestidorService;
import br.com.nord_tool_backend.service.FinanceiroProspeccaoService;
import br.com.nord_tool_backend.service.investimento.prospeccao.BancoCentralSgsProvider;
import br.com.nord_tool_backend.service.investimento.prospeccao.IndicadoresMercado;
import br.com.nord_tool_backend.service.investimento.prospeccao.SimuladorProspeccao;
import br.com.nord_tool_backend.service.investimento.prospeccao.TesouroDiretoProvider;
import br.com.nord_tool_backend.service.investimento.prospeccao.TituloTesouro;
import br.com.nord_tool_backend.service.financeiro.perfil.QuestionarioPerfil;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

@Service
public class FinanceiroProspeccaoServiceImpl implements FinanceiroProspeccaoService {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final Duration CACHE = Duration.ofHours(6);
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final BigDecimal MINIMO = BigDecimal.valueOf(100);
    private static final BigDecimal MAXIMO = BigDecimal.valueOf(100_000_000);

    private final BancoCentralSgsProvider bancoCentral;
    private final TesouroDiretoProvider tesouro;
    private final FinanceiroPerfilInvestidorService perfis;
    private final Clock clock;
    private volatile Instant buscaEm;
    private volatile IndicadoresMercado indicadores;
    private volatile List<TituloTesouro> titulos = List.of();

    public FinanceiroProspeccaoServiceImpl(BancoCentralSgsProvider bancoCentral, TesouroDiretoProvider tesouro,
            FinanceiroPerfilInvestidorService perfis, Clock clock) {
        this.bancoCentral = bancoCentral;
        this.tesouro = tesouro;
        this.perfis = perfis;
        this.clock = clock;
    }

    @Override
    public FinanceiroProspeccaoDto prospectar(BigDecimal valor, Integer anos, BigDecimal pcCdb, BigDecimal pcLci) {
        // obter() já exige a leitura do financeiro
        Optional<FinanceiroPerfilInvestidorDto> perfil = perfis.obter();
        BigDecimal v = valor == null ? BigDecimal.valueOf(10_000) : valor;
        int n = anos == null ? 3 : anos;
        BigDecimal cdb = pcCdb == null ? BigDecimal.valueOf(100) : pcCdb;
        BigDecimal lci = pcLci == null ? BigDecimal.valueOf(90) : pcLci;
        if (v.compareTo(MINIMO) < 0 || v.compareTo(MAXIMO) > 0) throw new EntradaInvalidaException("O valor deve ficar entre R$ 100 e R$ 100 milhões.");
        if (n < 1 || n > 30) throw new EntradaInvalidaException("O prazo deve ficar entre 1 e 30 anos.");
        if (fora(cdb) || fora(lci)) throw new EntradaInvalidaException("O percentual do CDI deve ficar entre 50% e 150%.");
        atualizar();
        IndicadoresMercado ind = indicadores;
        List<FinanceiroProspeccaoDto.Opcao> todas = SimuladorProspeccao.simular(v, n, ind, titulos, cdb, lci, LocalDate.now(clock.withZone(FUSO)));
        List<FinanceiroProspeccaoDto.Opcao> opcoes = perfil.map(p -> todas.stream().filter(o -> combina(o, p)).toList()).orElse(todas);
        return new FinanceiroProspeccaoDto(v, n, perfil.map(FinanceiroPerfilInvestidorDto::getCdPerfil).orElse(null),
                ind.selic(), dia(ind.dataSelic()), ind.cdi(), dia(ind.dataCdi()), ind.ipca12m(), dia(ind.dataIpca()),
                todas.size() - opcoes.size(), opcoes, QuestionarioPerfil.AVISO);
    }

    /** A classe precisa estar no perfil; quem precisa resgatar a qualquer dia não vê LCI e LCA (carência). */
    static boolean combina(FinanceiroProspeccaoDto.Opcao o, FinanceiroPerfilInvestidorDto p) {
        if (!p.getClasses().contains(o.getNmClasse())) return false;
        return !("DIARIA".equals(p.getCdLiquidez()) && "LCI e LCA".equals(o.getNmClasse()));
    }

    private synchronized void atualizar() {
        Instant agora = clock.instant();
        if (buscaEm != null && Duration.between(buscaEm, agora).compareTo(CACHE) < 0 && indicadores.cdi() != null) return;
        indicadores = bancoCentral.indicadores();
        titulos = tesouro.titulos();
        buscaEm = agora;
    }

    private static boolean fora(BigDecimal pc) {
        return pc.compareTo(BigDecimal.valueOf(50)) < 0 || pc.compareTo(BigDecimal.valueOf(150)) > 0;
    }

    private static String dia(LocalDate d) {
        return d == null ? null : d.format(DIA);
    }
}
