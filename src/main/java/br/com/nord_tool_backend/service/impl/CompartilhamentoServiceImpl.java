package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.AcessoArquivoDto;
import br.com.nord_tool_backend.dto.AlvosCompartilhamentoDto;
import br.com.nord_tool_backend.dto.CompartilhamentoHistoricoDto;
import br.com.nord_tool_backend.dto.CronogramaEquipeDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.ArquivoCompartilhamentoForm;
import br.com.nord_tool_backend.repository.BlocoArquivoRepository;
import br.com.nord_tool_backend.repository.BlocoNotasRepository;
import br.com.nord_tool_backend.repository.CompartilhamentoRepository;
import br.com.nord_tool_backend.repository.CronogramaEquipeRepository;
import br.com.nord_tool_backend.repository.CronogramaSemanalRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.CompartilhamentoService;
import br.com.nord_tool_backend.service.compartilhamento.AlcanceCompartilhamento;
import br.com.nord_tool_backend.service.compartilhamento.NivelArquivo;
import br.com.nord_tool_backend.service.compartilhamento.RecursoCompartilhado;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Compartilhamento genérico. Quem não tem acesso recebe 404 (não revela que o arquivo existe); quem vê, mas não é o
 * dono, recebe 403 ao tentar compartilhar.
 */
@Service
@RequiredArgsConstructor
public class CompartilhamentoServiceImpl implements CompartilhamentoService {

    static final String MSG_NAO_ENCONTRADO = "Arquivo não encontrado";
    static final String MSG_SO_DONO = "Só o dono do arquivo pode compartilhar ou mudar o acesso";

    private final CompartilhamentoRepository repository;
    private final BlocoNotasRepository cadernos;
    private final BlocoArquivoRepository arquivos;
    private final CronogramaSemanalRepository pessoas;
    private final CronogramaEquipeRepository equipes;
    private final AutorizacaoService autorizacao;

    @Override
    @Transactional(readOnly = true)
    public AcessoArquivoDto acessos(String recurso, Long id) {
        RecursoCompartilhado r = recurso(recurso);
        UsuarioAutenticado u = autorizacao.exigir(r.modulo(), Acao.LEITURA);
        Long dono = dono(r, id);
        NivelArquivo nivel = nivel(r, id, dono, u).orElseThrow(() -> new NaoEncontradoException(MSG_NAO_ENCONTRADO));
        return painel(r, id, dono, nivel);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AcessoArquivoDto definir(String recurso, Long id, ArquivoCompartilhamentoForm form) {
        RecursoCompartilhado r = recurso(recurso);
        UsuarioAutenticado u = autorizacao.exigir(r.modulo(), Acao.ESCRITA);
        Long dono = dono(r, id);
        exigirDono(r, id, dono, u);
        AlcanceCompartilhamento alcance = AlcanceCompartilhamento.de(form.getCdAlcance());
        if (alcance == null) throw new EntradaInvalidaException("Compartilhe com uma pessoa, uma equipe ou uma obra");
        NivelArquivo nivel = NivelArquivo.compartilhavel(form.getCdNivel());
        if (nivel == null) throw new EntradaInvalidaException("Escolha Ver ou Editar");
        Long alvo = form.getIdAlvo();
        if (alcance == AlcanceCompartilhamento.USUARIO && alvo.equals(dono)) throw new EntradaInvalidaException("Você já é o dono deste arquivo");
        exigirAlvoPermitido(r, alcance, alvo, u);
        String nome = repository.nomeDoAlvo(alcance.name(), alvo)
                .orElseThrow(() -> new EntradaInvalidaException("Pessoa, equipe ou obra não encontrada"));
        String antes = repository.nivelDoAlvo(r.name(), id, alcance.name(), alvo).orElse(null);
        if (!nivel.name().equals(antes)) {
            repository.definir(r.name(), id, alcance.name(), alvo, nivel.name(), u.getId());
            repository.registrarHistorico(r.name(), id, alcance.name(), alvo, nome, antes, nivel.name(), u.getId());
        }
        return painel(r, id, dono, NivelArquivo.DONO);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AcessoArquivoDto remover(String recurso, Long id, String alcance, Long alvo) {
        RecursoCompartilhado r = recurso(recurso);
        UsuarioAutenticado u = autorizacao.exigir(r.modulo(), Acao.LEITURA);
        Long dono = dono(r, id);
        boolean admin = admin(r, u);
        if (!admin) exigirDono(r, id, dono, u);
        AlcanceCompartilhamento a = AlcanceCompartilhamento.de(alcance);
        if (a == null) throw new EntradaInvalidaException("Alcance inválido");
        String antes = repository.nivelDoAlvo(r.name(), id, a.name(), alvo)
                .orElseThrow(() -> new NaoEncontradoException("Esse acesso não existe mais"));
        String nome = repository.nomeDoAlvo(a.name(), alvo).orElse(a.name().toLowerCase() + " #" + alvo);
        repository.remover(r.name(), id, a.name(), alvo);
        repository.registrarHistorico(r.name(), id, a.name(), alvo, nome, antes, null, u.getId());
        // O administrador que não é dono nem tem acesso recebe só a confirmação, sem a lista (não passa a ver o arquivo).
        Optional<NivelArquivo> meu = nivel(r, id, dono, u);
        return meu.isPresent() ? painel(r, id, dono, meu.get()) : new AcessoArquivoDto(dono, null, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CompartilhamentoHistoricoDto> historico(String recurso, Long id) {
        RecursoCompartilhado r = recurso(recurso);
        UsuarioAutenticado u = autorizacao.exigir(r.modulo(), Acao.LEITURA);
        Long dono = dono(r, id);
        if (!admin(r, u)) exigirDono(r, id, dono, u);
        return repository.historico(r.name(), id);
    }

    @Override
    @Transactional(readOnly = true)
    public AlvosCompartilhamentoDto alvos(String recurso) {
        RecursoCompartilhado r = recurso(recurso == null ? RecursoCompartilhado.CADERNO.name() : recurso);
        UsuarioAutenticado u = autorizacao.exigir(r.modulo(), Acao.ESCRITA);
        List<CronogramaEquipeDto> lista = equipes.listar(null, u.getId(), admin(r, u)).stream()
                .map(CronogramaEquipeServiceImpl::dto).collect(Collectors.toList());
        return new AlvosCompartilhamentoDto(pessoas.listarPessoas(), lista, repository.obrasDoUsuario(u.getId()));
    }

    // ---------- apoio ----------

    static RecursoCompartilhado recurso(String codigo) {
        RecursoCompartilhado r = RecursoCompartilhado.de(codigo);
        if (r == null) throw new EntradaInvalidaException("Esse tipo de arquivo ainda não pode ser compartilhado");
        return r;
    }

    private Long dono(RecursoCompartilhado r, Long id) {
        if (r == RecursoCompartilhado.CADERNO) {
            return cadernos.donoDoCaderno(id).orElseThrow(() -> new NaoEncontradoException(MSG_NAO_ENCONTRADO));
        }
        return arquivos.dono(id).orElseThrow(() -> new NaoEncontradoException(MSG_NAO_ENCONTRADO));
    }

    private Optional<NivelArquivo> nivel(RecursoCompartilhado r, Long id, Long dono, UsuarioAutenticado u) {
        if (dono.equals(u.getId())) return Optional.of(NivelArquivo.DONO);
        return repository.nivel(r.name(), id, u.getId()).map(NivelArquivo::compartilhavel);
    }

    private void exigirDono(RecursoCompartilhado r, Long id, Long dono, UsuarioAutenticado u) {
        if (dono.equals(u.getId())) return;
        if (repository.nivel(r.name(), id, u.getId()).isPresent()) throw new AcessoNegadoException(MSG_SO_DONO);
        throw new NaoEncontradoException(MSG_NAO_ENCONTRADO);
    }

    /** Equipe e obra: só as de quem compartilha (o administrador do módulo pode qualquer equipe). */
    private void exigirAlvoPermitido(RecursoCompartilhado r, AlcanceCompartilhamento alcance, Long alvo, UsuarioAutenticado u) {
        if (alcance == AlcanceCompartilhamento.EQUIPE
                && equipes.listar(null, u.getId(), admin(r, u)).stream().noneMatch(e -> alvo.equals(e.getId()))) {
            throw new EntradaInvalidaException("Escolha uma equipe de que você participa");
        }
        if (alcance == AlcanceCompartilhamento.OBRA
                && repository.obrasDoUsuario(u.getId()).stream().noneMatch(o -> alvo.equals(o.getId()))) {
            throw new EntradaInvalidaException("Escolha uma obra em que você trabalha");
        }
    }

    private static boolean admin(RecursoCompartilhado r, UsuarioAutenticado u) {
        return u.acao(r.modulo()).atende(Acao.ADMIN);
    }

    private AcessoArquivoDto painel(RecursoCompartilhado r, Long id, Long dono, NivelArquivo meu) {
        return new AcessoArquivoDto(dono, repository.nomeDoUsuario(dono).orElse("Usuário removido"), meu.name(),
                repository.listar(r.name(), id));
    }
}
