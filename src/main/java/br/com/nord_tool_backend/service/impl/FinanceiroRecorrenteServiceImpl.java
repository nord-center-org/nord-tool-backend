package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.FinanceiroFiltro;
import br.com.nord_tool_backend.dto.FinanceiroRecorrenteSugeridoDto;
import br.com.nord_tool_backend.repository.FinanceiroProjecaoRepository;
import br.com.nord_tool_backend.repository.FinanceiroRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.FinanceiroRecorrenteService;
import br.com.nord_tool_backend.service.financeiro.recorrencia.DetectorRecorrencia;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.YearMonth;
import java.util.List;

@Service
public class FinanceiroRecorrenteServiceImpl implements FinanceiroRecorrenteService {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private final FinanceiroRepository financeiro;
    private final FinanceiroProjecaoRepository projecao;
    private final Clock clock;
    private final AutorizacaoService autorizacao;

    public FinanceiroRecorrenteServiceImpl(FinanceiroRepository financeiro, FinanceiroProjecaoRepository projecao, Clock clock,
            AutorizacaoService autorizacao) {
        this.financeiro = financeiro;
        this.projecao = projecao;
        this.clock = clock;
        this.autorizacao = autorizacao;
    }

    @Override
    @Transactional(readOnly = true)
    public List<FinanceiroRecorrenteSugeridoDto> sugeridos(Long idPessoa) {
        autorizacao.exigir(Modulo.FINANCEIRO, Acao.LEITURA);
        YearMonth atual = YearMonth.from(LocalDate.now(clock.withZone(FUSO)));
        FinanceiroFiltro filtro = new FinanceiroFiltro(null, atual.minusMonths(5).atDay(1), atual.atEndOfMonth(), idPessoa,
                null, null, null, null);
        return DetectorRecorrencia.sugestoes(financeiro.listarLancamentos(filtro), projecao.listarRecorrencias());
    }
}
