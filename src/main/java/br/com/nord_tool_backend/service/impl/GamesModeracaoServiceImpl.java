package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.dto.GamesBanimentoDto;
import br.com.nord_tool_backend.dto.GamesDenunciaDto;
import br.com.nord_tool_backend.dto.GamesRecursoDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.GamesDecisaoRecursoForm;
import br.com.nord_tool_backend.form.GamesDenunciaForm;
import br.com.nord_tool_backend.form.GamesRevisaoForm;
import br.com.nord_tool_backend.repository.GamesModeracaoRepository;
import br.com.nord_tool_backend.repository.UsuarioRepository;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.GamesModeracaoService;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GamesModeracaoServiceImpl implements GamesModeracaoService {
    /** Janela da contagem de denúncias repetidas contra a mesma pessoa. */
    static final int JANELA_DIAS = 30;
    /** A partir de quantas pessoas diferentes a denúncia sobe na fila (só prioriza; quem decide é uma pessoa). */
    static final int LIMITE_PRIORIDADE = 3;
    private static final String SALA_VOZ = "SALA_VOZ";
    private final AutorizacaoService autorizacao;
    private final GamesModeracaoRepository moderacao;
    private final UsuarioRepository usuarios;
    private final GamesParticipacoes participacoes;
    private final Clock clock;

    private LocalDateTime agora() { return LocalDateTime.now(clock); }

    private Long admin() { return autorizacao.exigir(Modulo.GAMES, Acao.ADMIN).getId(); }

    @Override
    public void denunciar(GamesDenunciaForm form) {
        Modulo modulo = SALA_VOZ.equals(form.getLocal()) ? Modulo.REPERTORIO : Modulo.GAMES;
        Long eu = autorizacao.exigir(modulo, Acao.LEITURA).getId();
        if (eu.equals(form.getIdDenunciado())) throw new EntradaInvalidaException("Você não pode denunciar a si mesmo.");
        // Mesma resposta para conta inexistente, inativa ou fora da sala: não revela quem existe fora do contexto.
        boolean naSala = participacoes.juntos(form.getLocal(), form.getSala().trim(), eu, form.getIdDenunciado())
                && usuarios.buscarPorId(form.getIdDenunciado()).filter(u -> Boolean.TRUE.equals(u.getInAtivo())).isPresent();
        if (!naSala) throw new NaoEncontradoException("Não encontramos essa pessoa nessa sala nas últimas horas.");
        // Repetir a denúncia aberta não cria outra nem infla a contagem; para quem denuncia, o resultado é o mesmo.
        moderacao.denunciar(eu, form.getIdDenunciado(), form.getLocal(), form.getSala().trim(), form.getMotivo(),
                texto(form.getDetalhe()), agora());
    }

    @Override
    @Transactional(readOnly = true)
    public GamesBanimentoDto meuBanimento() {
        Long eu = autorizacao.exigirAutenticado().getId();
        return moderacao.banimentoVigente(eu, agora()).orElse(null);
    }

    @Override
    public void recorrer(Long banimento, String texto) {
        Long eu = autorizacao.exigirAutenticado().getId();
        if (!moderacao.recorrer(banimento, eu, texto.trim(), agora())) {
            throw new ConflitoException("Este banimento já tem recurso ou não está mais valendo.");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<GamesDenunciaDto> fila() {
        admin();
        return moderacao.denunciasAbertas(agora().minusDays(JANELA_DIAS), LIMITE_PRIORIDADE);
    }

    @Override
    @Transactional
    public void revisar(Long id, GamesRevisaoForm form) {
        Long eu = admin();
        GamesDenunciaDto denuncia = moderacao.denunciaAberta(id)
                .orElseThrow(() -> new NaoEncontradoException("Denúncia aberta não encontrada."));
        if (eu.equals(denuncia.getIdDenunciado())) {
            throw new AcessoNegadoException("Outra pessoa da moderação precisa revisar essa denúncia.");
        }
        boolean procede = Boolean.TRUE.equals(form.getProcedente());
        LocalDateTime agora = agora();
        if (!moderacao.revisar(id, procede ? "PROCEDENTE" : "IMPROCEDENTE", eu, agora)) {
            throw new ConflitoException("Essa denúncia já foi revisada.");
        }
        if (procede && form.getDias() > 0) {
            moderacao.banir(denuncia.getIdDenunciado(), agora, agora.plusDays(form.getDias()), denuncia.getMotivo(), id, eu);
        }
    }

    @Override
    public void revogar(Long banimento) {
        Long eu = admin();
        LocalDateTime agora = agora();
        Long titular = moderacao.titularDoBanimentoVigente(banimento, agora)
                .orElseThrow(() -> new NaoEncontradoException("Banimento vigente não encontrado."));
        if (eu.equals(titular)) throw new AcessoNegadoException("Outra pessoa da moderação precisa revogar esse banimento.");
        // A atualização também recusa o próprio titular, caso a leitura acima tenha corrido com outra mudança.
        if (!moderacao.revogar(banimento, eu, agora)) throw new NaoEncontradoException("Banimento vigente não encontrado.");
    }

    @Override
    @Transactional(readOnly = true)
    public List<GamesRecursoDto> recursos() {
        admin();
        return moderacao.recursosAbertos();
    }

    @Override
    @Transactional
    public void decidirRecurso(Long id, GamesDecisaoRecursoForm form) {
        Long eu = admin();
        GamesRecursoDto recurso = moderacao.recursoAberto(id)
                .orElseThrow(() -> new NaoEncontradoException("Recurso aberto não encontrado."));
        if (eu.equals(recurso.getIdUsuario())) {
            throw new AcessoNegadoException("Outra pessoa da moderação precisa decidir esse recurso.");
        }
        boolean aceito = Boolean.TRUE.equals(form.getAceito());
        LocalDateTime agora = agora();
        if (!moderacao.decidirRecurso(id, aceito ? "ACEITO" : "NEGADO", texto(form.getResposta()), eu, agora)) {
            throw new ConflitoException("Esse recurso já foi decidido.");
        }
        if (aceito) moderacao.revogar(recurso.getIdBanimento(), eu, agora);
    }

    private static String texto(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
