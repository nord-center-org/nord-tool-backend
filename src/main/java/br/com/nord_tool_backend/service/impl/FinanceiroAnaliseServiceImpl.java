package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.FinanceiroFiltro;
import br.com.nord_tool_backend.domain.FinanceiroRecorrencia;
import br.com.nord_tool_backend.dto.FinanceiroAnaliseDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.repository.FinanceiroProjecaoRepository;
import br.com.nord_tool_backend.repository.FinanceiroRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.FinanceiroAnaliseService;
import br.com.nord_tool_backend.service.financeiro.analise.AnaliseFinanceira;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;

@Service
public class FinanceiroAnaliseServiceImpl implements FinanceiroAnaliseService {

    private static final BigDecimal RESERVA_MAXIMA = BigDecimal.valueOf(90);

    private final FinanceiroRepository financeiro;
    private final FinanceiroProjecaoRepository projecao;
    private final AutorizacaoService autorizacao;

    public FinanceiroAnaliseServiceImpl(FinanceiroRepository financeiro, FinanceiroProjecaoRepository projecao, AutorizacaoService autorizacao) {
        this.financeiro = financeiro;
        this.projecao = projecao;
        this.autorizacao = autorizacao;
    }

    @Override
    @Transactional(readOnly = true)
    public FinanceiroAnaliseDto analisar(String competencia, Long idPessoa, BigDecimal pcReserva) {
        autorizacao.exigir(Modulo.FINANCEIRO, Acao.LEITURA);
        YearMonth mes = mes(competencia);
        BigDecimal reserva = pcReserva == null ? AnaliseFinanceira.RESERVA_PADRAO : pcReserva;
        if (reserva.signum() < 0 || reserva.compareTo(RESERVA_MAXIMA) > 0) {
            throw new EntradaInvalidaException("A reserva deve ficar entre 0% e 90% das entradas.");
        }
        YearMonth inicio = mes.minusMonths(AnaliseFinanceira.MESES);
        FinanceiroFiltro filtro = new FinanceiroFiltro(null, inicio.atDay(1), mes.minusMonths(1).atEndOfMonth(), idPessoa,
                null, null, null, null);
        List<FinanceiroRecorrencia> recorrencias = projecao.listarRecorrencias().stream()
                .filter(r -> idPessoa == null || idPessoa.equals(r.getIdPessoa())).toList();
        return AnaliseFinanceira.analisar(mes, financeiro.listarLancamentos(filtro), recorrencias, reserva);
    }

    private static YearMonth mes(String competencia) {
        try {
            return YearMonth.parse(competencia == null ? "" : competencia.trim());
        } catch (DateTimeParseException ex) {
            throw new EntradaInvalidaException("Competência inválida. Use o formato yyyy-MM (ex.: 2026-10).");
        }
    }
}
