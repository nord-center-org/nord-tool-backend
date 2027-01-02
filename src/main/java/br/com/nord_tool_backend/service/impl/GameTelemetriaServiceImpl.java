package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.GameTelemetriaDto;
import br.com.nord_tool_backend.domain.games.telemetria.GameTelemetriaAgregados;
import br.com.nord_tool_backend.domain.games.telemetria.GameTelemetriaRecebimento;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.LimiteRequisicoesException;
import br.com.nord_tool_backend.form.GameTelemetriaForm;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.GameTelemetriaService;
import java.time.Clock;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class GameTelemetriaServiceImpl implements GameTelemetriaService {
    private final AutorizacaoService autorizacao;
    private final GameTelemetriaRecebimento recebimento;

    public GameTelemetriaServiceImpl(AutorizacaoService autorizacao, Clock clock) {
        this.autorizacao = autorizacao;
        this.recebimento = new GameTelemetriaRecebimento(clock, new GameTelemetriaAgregados());
    }

    @Override
    public void receber(GameTelemetriaForm form) {
        Long conta = autorizacao.exigir(Modulo.GAMES, Acao.LEITURA).getId();
        if (conta == null || form == null || form.partidas() == null || form.quedas() == null) {
            throw new EntradaInvalidaException("Relato inválido.");
        }
        // Versão do protocolo atribuída aqui, nunca texto arbitrário fornecido pelo cliente.
        var relato = new GameTelemetriaAgregados.Relato(form.jogo(), "1", form.tela(), form.fpsMediana(),
                form.fpsPior5(), form.cargaMsMediana(), form.partidas(), form.quedas());
        switch (recebimento.receber(conta, Boolean.TRUE.equals(form.consentimento()), form.idEnvio(), relato)) {
            case ACEITO, REPETIDO -> { }
            case RECUSADO -> throw new EntradaInvalidaException("Relato inválido ou sem consentimento.");
            case LIMITE -> throw new LimiteRequisicoesException("Limite temporário de relatos atingido.");
        }
    }

    @Override
    public List<GameTelemetriaDto> painel() {
        autorizacao.exigir(Modulo.GAMES, Acao.ADMIN);
        return recebimento.painel().stream().map(l -> new GameTelemetriaDto(l.chave().jogo(),
                l.chave().tela(), l.relatos(), l.mediaFpsMedianas(), l.mediaFpsPior5(),
                l.mediaCargasMedianasMs(), l.partidas(), l.quedas())).toList();
    }
}
