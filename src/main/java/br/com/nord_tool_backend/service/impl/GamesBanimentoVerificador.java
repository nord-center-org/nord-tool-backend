package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.repository.GamesModeracaoRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * SPEC-37 E04: recusa no servidor a entrada de quem tem banimento vigente nas salas de jogo e de voz, inclusive por
 * código ou link. Quem chama já autorizou o usuário; aqui só se confere o banimento.
 */
@Component
@RequiredArgsConstructor
public class GamesBanimentoVerificador {
    private static final DateTimeFormatter FIM = DateTimeFormatter.ofPattern("dd/MM 'às' HH:mm");
    private final GamesModeracaoRepository moderacao;
    private final Clock clock;
    private final GamesParticipacoes participacoes;

    public void exigirSemBanimento(Long usuario) {
        bloqueio(usuario).ifPresent(motivo -> { throw new AcessoNegadoException(motivo); });
    }

    /** Motivo da recusa quando há banimento vigente; usado também na admissão do WebSocket, com o ingresso já emitido. */
    public Optional<String> bloqueio(Long usuario) {
        if (usuario == null) return Optional.empty();
        return moderacao.banimentoVigente(usuario, LocalDateTime.now(clock)).map(b -> "Você está sem acesso às salas até "
                + FIM.format(b.getFim()) + ". Se discordar, envie um recurso.");
    }

    /** Registra a admissão numa sala, base da denúncia entre quem esteve junto (SPEC-37 E04). */
    public void registrarParticipacao(String local, String sala, Object instancia, Long usuario) {
        participacoes.registrar(local, sala, instancia, usuario);
    }
}
