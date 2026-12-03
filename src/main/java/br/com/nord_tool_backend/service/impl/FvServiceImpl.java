package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.FvDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.FvConfigForm;
import br.com.nord_tool_backend.form.FvIniciosForm;
import br.com.nord_tool_backend.form.FvRegistroForm;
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
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Controle de FVs (fichas de verificação) por ciclo da Escadinha. Cada ciclo tem a lista de FVs que exige; quando o
 * ciclo começa num pavimento da torre (primeira atividade marcada na Escadinha) e já tem FVs configuradas, o início é registrado uma única vez e
 * as FVs configuradas naquele momento viram "pendente criar". Mudar a configuração vale para os próximos inícios.
 * O status é manual; a integração com o Snag fica para depois e não é necessária para nada daqui funcionar.
 */
@Service
@RequiredArgsConstructor
public class FvServiceImpl implements FvService {

    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    static final String PENDENTE = "PENDENTE_CRIAR";
    static final Set<String> STATUS = Set.of(PENDENTE, "ABERTA", "EM_ANDAMENTO", "APROVADA", "REPROVADA", "CANCELADA");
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
        UsuarioAutenticado u = autorizacao.exigirAutenticado();
        if (!u.acao(Modulo.FVS).atende(Acao.LEITURA) && !u.acao(Modulo.ESCADINHA).atende(Acao.LEITURA)) {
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
            int criadas = repository.registrarInicio(obra, i.getIdTorre(), i.getPavimento(), i.getCiclo(), u.getId(), agora);
            if (criadas >= 0) {
                r.setNovos(r.getNovos() + 1);
                r.setPendencias(r.getPendencias() + criadas);
            }
        }
        return r;
    }

    @Override
    public List<FvDto.Inicio> inicios() {
        autorizacao.exigir(Modulo.FVS, Acao.LEITURA);
        return repository.inicios(contexto.obraEscolhida());
    }

    @Override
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
        Long id = repository.inserir(obra, form.getIdTorre(), form.getPavimento(), form.getCiclo(), nome, link, status(form.getStatus(), link), u.getId(), agora());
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
        repository.alterar(obra, id, nome, link, status(form.getStatus(), link), u.getId(), agora());
        return buscar(obra, id);
    }

    @Override
    @Transactional
    public void excluir(Long id) {
        autorizacao.exigir(Modulo.FVS, Acao.ESCRITA);
        if (repository.excluir(contexto.obraEscolhida(), id) == 0) throw new NaoEncontradoException("FV não encontrada");
    }

    private FvDto.Registro buscar(Long obra, Long id) {
        return repository.registros(obra, id).stream().findFirst().orElseThrow(() -> new NaoEncontradoException("FV não encontrada"));
    }

    /**
     * Status da FV: sem link ela continua "pendente criar" (a não ser que seja cancelada); ao receber o link, uma FV
     * pendente passa a "aberta" sozinha.
     */
    static String status(String pedido, String link) {
        String s = pedido == null || pedido.isBlank() ? null : pedido.trim().toUpperCase(Locale.ROOT);
        if (s != null && !STATUS.contains(s)) throw new EntradaInvalidaException("Status inválido: " + pedido);
        if ("CANCELADA".equals(s)) return s;
        if (link == null) return PENDENTE;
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
