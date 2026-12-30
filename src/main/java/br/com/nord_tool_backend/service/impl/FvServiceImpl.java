package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.FvDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.FvConfigForm;
import br.com.nord_tool_backend.form.FvIniciosForm;
import br.com.nord_tool_backend.form.FvRegistroForm;
import br.com.nord_tool_backend.form.FvStatusLoteForm;
import br.com.nord_tool_backend.repository.FvRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.ContextoFaseService;
import br.com.nord_tool_backend.service.FvService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Controle de FVs (fichas de verificação) por ciclo da Escadinha. Cada ciclo tem a lista de FVs que exige; quando o
 * ciclo começa num pavimento da torre (primeira atividade marcada na Escadinha) e já tem FVs configuradas, o início é registrado uma única vez e
 * as FVs configuradas naquele momento viram "pendente criar". Mudar a configuração vale para os próximos inícios.
 * O status é manual; a integração com o Snag fica para depois e não é necessária para nada daqui funcionar.
 * <p>v2: sem link só valem Pendente criar e Cancelada (os outros status são recusados com mensagem); cancelar pede motivo;
 * FV automática não é excluída (só o ADMIN do módulo exclui), é cancelada; cada criação, link e mudança de status vira uma
 * linha de histórico; FV reprovada pode abrir reinspeção; status em lote; início sem pendências na primeira configuração.
 */
@Service
@RequiredArgsConstructor
public class FvServiceImpl implements FvService {

    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    static final String PENDENTE = "PENDENTE_CRIAR";
    static final String CANCELADA = "CANCELADA";
    static final String REPROVADA = "REPROVADA";
    static final Set<String> STATUS = Set.of(PENDENTE, "ABERTA", "EM_ANDAMENTO", "APROVADA", REPROVADA, CANCELADA);
    /** Reinspeção nesses status impede abrir outra: ela ainda está em aberto ou já resolveu a reprovação. */
    private static final Set<String> REINSPECAO_ENCERRADA = Set.of(REPROVADA, CANCELADA);
    static final String SEM_LINK = "Cole o link do Snag antes de mudar o status";
    static final String EVENTO_CRIACAO = "CRIACAO";
    static final String EVENTO_LINK = "LINK";
    static final String EVENTO_STATUS = "STATUS";
    static final String EVENTO_REINSPECAO = "REINSPECAO";
    private static final int MAX_NOME = 150;
    private static final Pattern ID = Pattern.compile("^[A-Za-z0-9_.-]{1,64}$");
    private static final Pattern LINK = Pattern.compile("^https?://\\S+$", Pattern.CASE_INSENSITIVE);

    private final FvRepository repository;
    private final AutorizacaoService autorizacao;
    private final ContextoFaseService contexto;
    private final Clock clock;

    private LocalDateTime agora() {
        return LocalDateTime.now(clock.withZone(FUSO)).withNano(0);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FvDto.ConfigCiclo> config() {
        autorizacao.exigir(Modulo.FVS, Acao.LEITURA);
        List<FvDto.ConfigCiclo> r = new ArrayList<>();
        repository.config(contexto.obraEscolhida()).forEach((ciclo, fvs) -> {
            FvDto.ConfigCiclo c = new FvDto.ConfigCiclo();
            c.setCdCiclo(ciclo);
            c.setFvs(fvs);
            r.add(c);
        });
        return r;
    }

    @Override
    @Transactional
    public FvDto.ConfigCiclo configurar(String ciclo, FvConfigForm form) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.FVS, Acao.ESCRITA);
        if (ciclo == null || !ID.matcher(ciclo).matches()) throw new EntradaInvalidaException("Ciclo inválido");
        Set<String> vistos = new HashSet<>();
        List<String> fvs = new ArrayList<>();
        for (String bruto : form.getFvs()) {
            String nome = limpo(bruto);
            if (nome == null) continue;
            if (nome.length() > 150) throw new EntradaInvalidaException("Nome de FV com mais de 150 caracteres: " + nome.substring(0, 40) + "…");
            if (vistos.add(nome.toLowerCase(Locale.ROOT))) fvs.add(nome);
        }
        repository.substituirConfig(contexto.obraEscolhida(), ciclo, fvs, u.getId(), agora());
        FvDto.ConfigCiclo c = new FvDto.ConfigCiclo();
        c.setCdCiclo(ciclo);
        c.setFvs(fvs);
        return c;
    }

    /**
     * Quem marca a Escadinha também registra os inícios (sem precisar de acesso às FVs); quem vê as FVs também pode,
     * porque a tela de FVs sincroniza ao abrir.
     */
    @Override
    @Transactional
    public FvDto.Inicios registrarInicios(FvIniciosForm form) {
        // Gravar sem pendências é decisão de quem configura as FVs (v2): exige escrita no módulo.
        boolean gerar = !Boolean.FALSE.equals(form.getGerarPendencias());
        UsuarioAutenticado u = gerar ? autorizacao.exigirAutenticado() : autorizacao.exigir(Modulo.FVS, Acao.ESCRITA);
        if (gerar && !u.acao(Modulo.FVS).atende(Acao.LEITURA) && !u.acao(Modulo.ESCADINHA).atende(Acao.LEITURA)) {
            autorizacao.exigir(Modulo.FVS, Acao.LEITURA);
        }
        Long obra = contexto.obraEscolhida();
        LocalDateTime agora = agora();
        FvDto.Inicios r = new FvDto.Inicios();
        Set<Long> torresOk = new HashSet<>();
        Set<String> vistos = new LinkedHashSet<>();
        for (FvIniciosForm.Item i : form.getInicios()) {
            if (!vistos.add(i.getIdTorre() + "|" + i.getPavimento() + "|" + i.getCiclo())) continue;
            if (!torresOk.contains(i.getIdTorre())) {
                if (!repository.torreDaObra(obra, i.getIdTorre())) throw new NaoEncontradoException("Torre não encontrada nesta obra");
                torresOk.add(i.getIdTorre());
            }
            int criadas = repository.registrarInicio(obra, i.getIdTorre(), i.getPavimento(), i.getCiclo(), u.getId(), agora, gerar);
            if (criadas >= 0) {
                r.setNovos(r.getNovos() + 1);
                r.setPendencias(r.getPendencias() + criadas);
            }
        }
        return r;
    }

    @Override
    @Transactional(readOnly = true)
    public List<FvDto.Inicio> inicios() {
        autorizacao.exigir(Modulo.FVS, Acao.LEITURA);
        return repository.inicios(contexto.obraEscolhida());
    }

    @Override
    @Transactional(readOnly = true)
    public List<FvDto.Registro> registros() {
        autorizacao.exigir(Modulo.FVS, Acao.LEITURA);
        return repository.registros(contexto.obraEscolhida(), null);
    }

    @Override
    @Transactional
    public FvDto.Registro cadastrar(FvRegistroForm form) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.FVS, Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        if (form.getIdTorre() == null || form.getPavimento() == null || form.getCiclo() == null) {
            throw new EntradaInvalidaException("Informe a torre, o pavimento e o ciclo da FV");
        }
        if (!repository.torreDaObra(obra, form.getIdTorre())) throw new NaoEncontradoException("Torre não encontrada nesta obra");
        String nome = limpo(form.getNome());
        if (repository.nomeEmUso(form.getIdTorre(), form.getPavimento(), form.getCiclo(), nome, null)) {
            throw new EntradaInvalidaException("Já existe a FV \"" + nome + "\" neste pavimento e ciclo");
        }
        String link = link(form.getLink());
        String status = status(form.getStatus(), link);
        LocalDateTime agora = agora();
        Long id = repository.inserir(obra, form.getIdTorre(), form.getPavimento(), form.getCiclo(), nome, link, status, null, u.getId(), agora);
        repository.registrarEvento(id, EVENTO_CRIACAO, null, status, link, null, u.getId(), agora);
        return buscar(obra, id);
    }

    @Override
    @Transactional
    public FvDto.Registro alterar(Long id, FvRegistroForm form) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.FVS, Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        FvDto.Registro atual = buscar(obra, id);
        String nome = limpo(form.getNome());
        if (repository.nomeEmUso(atual.getIdTorre(), atual.getCdPavimento(), atual.getCdCiclo(), nome, id)) {
            throw new EntradaInvalidaException("Já existe a FV \"" + nome + "\" neste pavimento e ciclo");
        }
        String link = link(form.getLink());
        String status = status(form.getStatus(), link);
        mudar(obra, atual, nome, link, status, limpo(form.getMotivo()), u.getId(), agora());
        return buscar(obra, id);
    }

    /**
     * Grava a mudança e a linha de histórico: status diferente vira STATUS (com o link e, se cancelada, o motivo); só o
     * link diferente vira LINK; trocar só o nome não entra no histórico.
     */
    private void mudar(Long obra, FvDto.Registro atual, String nome, String link, String status, String motivo, Long idUsuario, LocalDateTime agora) {
        boolean mudouStatus = !status.equals(atual.getCdStatus());
        if (mudouStatus && CANCELADA.equals(status) && motivo == null) {
            throw new EntradaInvalidaException("Informe o motivo do cancelamento da FV \"" + atual.getNmFv() + "\"");
        }
        repository.alterar(obra, atual.getId(), nome, link, status, idUsuario, agora);
        if (mudouStatus) {
            String obs = CANCELADA.equals(status) ? motivo : null;
            repository.registrarEvento(atual.getId(), EVENTO_STATUS, atual.getCdStatus(), status, link, obs, idUsuario, agora);
        } else if (!Objects.equals(link, atual.getTxLink())) {
            repository.registrarEvento(atual.getId(), EVENTO_LINK, atual.getCdStatus(), status, link, null, idUsuario, agora);
        }
    }

    /** FV automática não se exclui (some a cobrança sem rastro): cancela-se com motivo. Só o ADMIN do módulo exclui. */
    @Override
    @Transactional
    public void excluir(Long id) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.FVS, Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        FvDto.Registro atual = buscar(obra, id);
        if (atual.isAutomatica() && !u.acao(Modulo.FVS).atende(Acao.ADMIN)) {
            throw new EntradaInvalidaException("A FV \"" + atual.getNmFv() + "\" veio do início do ciclo: use Cancelar e informe o motivo");
        }
        if (repository.excluir(obra, id) == 0) throw new NaoEncontradoException("FV não encontrada");
    }

    @Override
    @Transactional(readOnly = true)
    public List<FvDto.Evento> historico(Long id) {
        autorizacao.exigir(Modulo.FVS, Acao.LEITURA);
        Long obra = contexto.obraEscolhida();
        buscar(obra, id);
        return repository.historico(obra, id);
    }

    /**
     * Reinspeção de uma FV reprovada: nova FV "pendente criar" no mesmo pavimento e ciclo, chamada "&lt;nome&gt; (reinspeção N)"
     * e ligada à FV original da cadeia (a reinspeção de uma reinspeção aponta para a mesma original). Só uma reinspeção em
     * aberto por vez; depois de uma aprovada, a reprovação está resolvida e não se abre outra.
     */
    @Override
    @Transactional
    public FvDto.Registro abrirReinspecao(Long id) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.FVS, Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        FvDto.Registro reprovada = buscar(obra, id);
        if (!REPROVADA.equals(reprovada.getCdStatus())) throw new EntradaInvalidaException("Só uma FV reprovada pode ter reinspeção");
        Long idOrigem = reprovada.getIdFvOrigem() == null ? reprovada.getId() : reprovada.getIdFvOrigem();
        FvDto.Registro original = idOrigem.equals(reprovada.getId()) ? reprovada : buscar(obra, idOrigem);
        List<String> anteriores = repository.statusDasReinspecoes(obra, idOrigem);
        if (anteriores.stream().anyMatch(s -> !REINSPECAO_ENCERRADA.contains(s))) {
            throw new EntradaInvalidaException("A FV \"" + original.getNmFv() + "\" já tem reinspeção em aberto ou aprovada");
        }
        int n = anteriores.size() + 1;
        String nome = nomeReinspecao(original.getNmFv(), n);
        while (repository.nomeEmUso(reprovada.getIdTorre(), reprovada.getCdPavimento(), reprovada.getCdCiclo(), nome, null)) {
            nome = nomeReinspecao(original.getNmFv(), ++n);
        }
        LocalDateTime agora = agora();
        Long novo = repository.inserir(obra, reprovada.getIdTorre(), reprovada.getCdPavimento(), reprovada.getCdCiclo(), nome, null, PENDENTE, idOrigem,
                u.getId(), agora);
        repository.registrarEvento(novo, EVENTO_CRIACAO, null, PENDENTE, null, "Reinspeção de " + reprovada.getNmFv(), u.getId(), agora);
        repository.registrarEvento(reprovada.getId(), EVENTO_REINSPECAO, REPROVADA, REPROVADA, reprovada.getTxLink(), nome, u.getId(), agora);
        return buscar(obra, novo);
    }

    /** "&lt;nome&gt; (reinspeção N)", cortando o nome para caber nos 150 caracteres. */
    static String nomeReinspecao(String original, int n) {
        String sufixo = " (reinspeção " + n + ")";
        String base = original.length() + sufixo.length() > MAX_NOME ? original.substring(0, MAX_NOME - sufixo.length()).trim() : original;
        return base + sufixo;
    }

    /**
     * Mesmo status para várias FVs numa transação: cada uma passa pela regra de {@link #status} (sem link, só Pendente
     * criar ou Cancelada) e as que não passam ficam de fora com o motivo, sem impedir as outras.
     */
    @Override
    @Transactional
    public FvDto.StatusEmLote alterarStatus(FvStatusLoteForm form) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.FVS, Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        String pedido = form.getStatus().trim().toUpperCase(Locale.ROOT);
        if (!STATUS.contains(pedido)) throw new EntradaInvalidaException("Status inválido: " + form.getStatus());
        String motivo = limpo(form.getMotivo());
        if (CANCELADA.equals(pedido) && motivo == null) throw new EntradaInvalidaException("Informe o motivo do cancelamento");
        Map<Long, FvDto.Registro> daObra = new HashMap<>();
        for (FvDto.Registro r : repository.registros(obra, null)) daObra.put(r.getId(), r);
        LocalDateTime agora = agora();
        FvDto.StatusEmLote r = new FvDto.StatusEmLote();
        for (Long id : new LinkedHashSet<>(form.getIds())) {
            FvDto.Registro atual = daObra.get(id);
            if (atual == null) {
                r.getRecusadas().add(recusa(id, null, "FV não encontrada"));
                continue;
            }
            String novo;
            try {
                novo = status(pedido, atual.getTxLink());
            } catch (EntradaInvalidaException e) {
                r.getRecusadas().add(recusa(id, atual.getNmFv(), e.getMessage()));
                continue;
            }
            if (!novo.equals(atual.getCdStatus())) mudar(obra, atual, atual.getNmFv(), atual.getTxLink(), novo, motivo, u.getId(), agora);
            r.getAtualizadas().add(id);
        }
        return r;
    }

    private static FvDto.Recusa recusa(Long id, String nome, String motivo) {
        FvDto.Recusa x = new FvDto.Recusa();
        x.setId(id);
        x.setNmFv(nome);
        x.setMotivo(motivo);
        return x;
    }

    private FvDto.Registro buscar(Long obra, Long id) {
        return repository.registros(obra, id).stream().findFirst().orElseThrow(() -> new NaoEncontradoException("FV não encontrada"));
    }

    /**
     * Status da FV: sem link só valem "pendente criar" e "cancelada"; pedir outro status sem link é recusado com mensagem
     * (v2; antes voltava para pendente em silêncio). Ao receber o link, uma FV pendente passa a "aberta" sozinha.
     */
    static String status(String pedido, String link) {
        String s = pedido == null || pedido.isBlank() ? null : pedido.trim().toUpperCase(Locale.ROOT);
        if (s != null && !STATUS.contains(s)) throw new EntradaInvalidaException("Status inválido: " + pedido);
        if (CANCELADA.equals(s)) return s;
        if (link == null) {
            if (s == null || PENDENTE.equals(s)) return PENDENTE;
            throw new EntradaInvalidaException(SEM_LINK);
        }
        return s == null || PENDENTE.equals(s) ? "ABERTA" : s;
    }

    static String link(String bruto) {
        String l = limpo(bruto);
        if (l == null) return null;
        if (!LINK.matcher(l).matches()) throw new EntradaInvalidaException("O link do Snag precisa começar com http:// ou https://");
        return l;
    }

    private static String limpo(String s) {
        if (s == null) return null;
        String t = s.trim().replaceAll("\\s+", " ");
        return t.isEmpty() ? null : t;
    }
}
