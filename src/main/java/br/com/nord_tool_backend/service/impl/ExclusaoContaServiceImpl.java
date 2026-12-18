package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.Usuario;
import br.com.nord_tool_backend.dto.ExclusaoContaDto;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.SolicitarExclusaoForm;
import br.com.nord_tool_backend.repository.SolicitacaoExclusaoRepository;
import br.com.nord_tool_backend.repository.UsuarioRepository;
import br.com.nord_tool_backend.service.AcessoService;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.EmailService;
import br.com.nord_tool_backend.service.ExclusaoContaService;
import br.com.nord_tool_backend.service.LimiteTentativasService;
import br.com.nord_tool_backend.service.SessaoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Set;
import java.util.UUID;

/**
 * SPEC-20 E05. O pedido fica em aberto por {@link #DIAS_ARREPENDIMENTO} dias (P4); nesse prazo a pessoa cancela. A
 * exclusão é só do perfil pessoal: nada aqui mexe na empresa (P5). A última pessoa administradora não pode pedir
 * (regra global de Acessos enquanto a SPEC-21 não separar as contas por empresa).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExclusaoContaServiceImpl implements ExclusaoContaService {

    static final int DIAS_ARREPENDIMENTO = 15;
    static final int MAX_TENTATIVAS = 5;
    static final String CD_ULTIMO_ADMIN = "ULTIMO_ADMIN";
    static final String CD_JA_PEDIDA = "EXCLUSAO_JA_PEDIDA";
    static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm");

    private final SolicitacaoExclusaoRepository repository;
    private final UsuarioRepository usuarios;
    private final AutorizacaoService autorizacao;
    private final AcessoService acessos;
    private final PasswordEncoder passwordEncoder;
    private final LimiteTentativasService limite;
    private final EmailService email;
    private final SessaoService sessoes;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public ExclusaoContaDto situacao() {
        return dto(repository.buscarAberta(autorizacao.exigirAutenticado().getId()).orElse(null));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ExclusaoContaDto solicitar(SolicitarExclusaoForm form) {
        Long id = autorizacao.exigirAutenticado().getId();
        limite.registrar("exclusao-usuario:" + id, MAX_TENTATIVAS);
        Usuario usuario = usuarios.buscarPorId(id).orElseThrow(() -> new NaoEncontradoException("Usuário não encontrado"));
        if (!passwordEncoder.matches(form.getSenha(), usuario.getNmSenhaHash())) throw new EntradaInvalidaException("Senha incorreta");
        if (repository.buscarAberta(id).isPresent()) {
            throw new ConflitoException(CD_JA_PEDIDA, "A exclusão da sua conta já foi pedida. Você pode cancelar até a data indicada.");
        }
        Set<Long> admins = acessos.administradoresAtivos();
        if (admins.contains(id) && admins.size() == 1) {
            throw new NegocioException(CD_ULTIMO_ADMIN, "Você é a única pessoa administradora. Antes de pedir a exclusão, "
                    + "dê o acesso de administrador a outra pessoa em Acessos.");
        }
        LocalDateTime agora = LocalDateTime.now(clock);
        LocalDateTime limiteCancelamento = agora.plusDays(DIAS_ARREPENDIMENTO);
        repository.inserir(id, agora, limiteCancelamento);
        email.enfileirar(usuario.getNmEmail(), "EXCLUSAO_PEDIDA", "NordTool — pedido de exclusão da conta",
                "Olá, " + usuario.getNmNome() + ".\n\n"
                        + "Recebemos o pedido para excluir a sua conta no NordTool. Até " + limiteCancelamento.format(DATA_HORA)
                        + " você pode cancelar em Configurações > Meus dados. Depois disso, os seus dados pessoais serão apagados.\n"
                        + "Se não foi você, entre no NordTool, cancele o pedido e troque a sua senha.");
        return dto(new SolicitacaoExclusaoRepository.Solicitacao(null, agora, limiteCancelamento));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ExclusaoContaDto cancelar() {
        Long id = autorizacao.exigirAutenticado().getId();
        SolicitacaoExclusaoRepository.Solicitacao aberta = repository.buscarAberta(id)
                .orElseThrow(() -> new NaoEncontradoException("Não há pedido de exclusão em aberto"));
        if (!repository.cancelar(aberta.id(), LocalDateTime.now(clock))) {
            throw new NaoEncontradoException("Não há pedido de exclusão em aberto");
        }
        usuarios.buscarPorId(id).ifPresent(u -> email.enfileirar(u.getNmEmail(), "EXCLUSAO_CANCELADA", "NordTool — exclusão da conta cancelada",
                "Olá, " + u.getNmNome() + ".\n\nO pedido de exclusão da sua conta no NordTool foi cancelado. Nada foi apagado."));
        return dto(null);
    }

    /**
     * Sem transação aqui: cada pedido roda na sua, dentro do repositório, e a falha de uma pessoa não impede as outras
     * (o pedido continua em aberto e volta na rodada seguinte). Sem usuário logado: é rotina do sistema.
     */
    @Override
    @Scheduled(cron = "${nord-tool.exclusao.cron:0 17 3 * * *}", zone = "America/Sao_Paulo")
    public int executarVencidos() {
        int executados = 0;
        for (SolicitacaoExclusaoRepository.Vencida v : repository.vencidas(LocalDateTime.now(clock))) {
            try {
                if (executar(v)) executados++;
            } catch (RuntimeException e) {
                log.error("Exclusão de conta: pedido {} não executado, tenta de novo na próxima rodada: {}", v.id(), e.getMessage());
            }
        }
        return executados;
    }

    private boolean executar(SolicitacaoExclusaoRepository.Vencida v) {
        Set<Long> admins = acessos.administradoresAtivos();
        if (admins.contains(v.idUsuario()) && admins.size() == 1) {
            log.warn("Exclusão de conta: pedido {} aguardando, a pessoa virou a única administradora", v.id());
            return false;
        }
        Usuario usuario = usuarios.buscarPorId(v.idUsuario()).orElse(null);
        int arquivos = repository.executar(v.id(), v.idUsuario(), passwordEncoder.encode(UUID.randomUUID().toString()),
                LocalDateTime.now(clock));
        if (arquivos < 0) return false;
        sessoes.invalidar(v.idUsuario());
        log.info("Exclusão de conta: pedido {} executado ({} arquivos apagados)", v.id(), arquivos);
        if (usuario != null) {
            // Direto, fora da fila: a fila guardaria o endereço que acabou de ser apagado.
            email.enviar(usuario.getNmEmail(), "NordTool — conta excluída", "Olá.\n\nComo você pediu, os seus dados pessoais "
                    + "foram apagados do NordTool. Os registros feitos para a empresa ficaram sem o seu nome, e os registros de "
                    + "acesso ficam guardados só pelo prazo da lei.");
        }
        return true;
    }

    private static ExclusaoContaDto dto(SolicitacaoExclusaoRepository.Solicitacao s) {
        if (s == null) return new ExclusaoContaDto(false, null, null);
        return new ExclusaoContaDto(true, s.pedido().format(DATA_HORA), s.limite().format(DATA_HORA));
    }
}
