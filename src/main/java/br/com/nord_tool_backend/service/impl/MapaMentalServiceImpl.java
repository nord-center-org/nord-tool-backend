package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.MapaMentalDto;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.MapaMentalForm;
import br.com.nord_tool_backend.repository.MapaMentalRepository;
import br.com.nord_tool_backend.repository.MapaMentalRepository.EtapaCronograma;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.MapaMentalService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Mapas mentais (FUNC-11). O mapa inteiro é um JSON (a tela desenha e calcula os layouts); o backend guarda,
 * confere o acesso e evita sobrescrever (nr_versao).
 * <ul>
 *   <li>LIVRE: pessoal; MAPAS_MENTAIS com LEITURA vê os seus, com ESCRITA cria e altera.</li>
 *   <li>FLUXO: da equipe; FLUXO_ATIVIDADES com LEITURA vê todos, com ESCRITA cria e altera; excluir o de outra
 *   pessoa exige ADMIN.</li>
 *   <li>Cada etapa de um FLUXO com prazo vira um item (categoria Engenharia) do Cronograma semanal do dono do
 *   fluxo; o mapa manda: salvar atualiza nome, prazo e status, e tirar o prazo ou o nó apaga o item.</li>
 * </ul>
 */
@Service
public class MapaMentalServiceImpl implements MapaMentalService {

    static final String LIVRE = "LIVRE";
    static final String FLUXO = "FLUXO";
    static final int MAX_MAPAS = 200;
    /** Um mapa com milhares de nós e notas cabe com folga. */
    static final int MAX_CONTEUDO = 2_000_000;
    static final String MSG_NAO_ENCONTRADO = "Mapa não encontrado.";
    /** Teto de etapas levadas ao cronograma por fluxo. */
    static final int MAX_ETAPAS_CRONOGRAMA = 300;
    private static final Map<String, String> STATUS_CRONOGRAMA = Map.of(
            "a-fazer", "pendentes", "fazendo", "executar", "bloqueado", "aguardar", "feito", "finalizada");

    private final MapaMentalRepository repository;
    private final AutorizacaoService autorizacao;
    private final ObjectMapper mapper;

    public MapaMentalServiceImpl(MapaMentalRepository repository, AutorizacaoService autorizacao, ObjectMapper mapper) {
        this.repository = repository;
        this.autorizacao = autorizacao;
        this.mapper = mapper;
    }

    private static Modulo modulo(String tipo) {
        return FLUXO.equals(tipo) ? Modulo.FLUXO_ATIVIDADES : Modulo.MAPAS_MENTAIS;
    }

    private static String tipo(String tipo) {
        if (tipo == null || LIVRE.equals(tipo)) return LIVRE;
        if (FLUXO.equals(tipo)) return FLUXO;
        throw new EntradaInvalidaException("Tipo inválido");
    }

    /** O mapa, se a pessoa pode vê-lo com o nível pedido; um LIVRE de outra pessoa é "não encontrado". */
    private MapaMentalDto mapa(Long id, Acao acao) {
        MapaMentalDto m = repository.buscar(id).orElseThrow(() -> new NaoEncontradoException(MSG_NAO_ENCONTRADO));
        UsuarioAutenticado u = autorizacao.exigir(modulo(m.getCdTipo()), acao);
        if (LIVRE.equals(m.getCdTipo()) && !u.getId().equals(m.getIdDono())) throw new NaoEncontradoException(MSG_NAO_ENCONTRADO);
        return m;
    }

    private static String titulo(String t) {
        String limpo = t == null ? "" : t.trim();
        if (limpo.isEmpty()) throw new EntradaInvalidaException("Dê um nome ao mapa");
        return limpo.length() > 120 ? limpo.substring(0, 120) : limpo;
    }

    /** Aceita só um objeto JSON com o nó central ("raiz"), até 2 MB. */
    private String conteudo(String json) {
        if (json.length() > MAX_CONTEUDO) throw new EntradaInvalidaException("O mapa passou de 2 MB. Divida em mapas menores.");
        try {
            JsonNode no = mapper.readTree(json);
            if (no == null || !no.isObject() || !no.path("raiz").isObject()) throw new EntradaInvalidaException("Mapa inválido.");
        } catch (JacksonException e) {
            throw new EntradaInvalidaException("Mapa inválido.", e);
        }
        return json;
    }

    private String inicial(String titulo) {
        ObjectNode raiz = mapper.createObjectNode().put("id", "raiz").put("texto", titulo);
        raiz.putArray("filhos");
        ObjectNode mapa = mapper.createObjectNode().put("layout", "radial");
        mapa.set("raiz", raiz);
        return mapa.toString();
    }

    @Override
    @Transactional(readOnly = true)
    public List<MapaMentalDto> listar(String tipo) {
        String t = tipo(tipo);
        UsuarioAutenticado u = autorizacao.exigir(modulo(t), Acao.LEITURA);
        return repository.listar(t, u.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public MapaMentalDto abrir(Long id) {
        return mapa(id, Acao.LEITURA);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MapaMentalDto criar(MapaMentalForm form) {
        String t = tipo(form.getCdTipo());
        UsuarioAutenticado u = autorizacao.exigir(modulo(t), Acao.ESCRITA);
        if (repository.contar(u.getId()) >= MAX_MAPAS) {
            throw new NegocioException("Você chegou ao limite de " + MAX_MAPAS + " mapas. Exclua algum para criar outro.");
        }
        String titulo = titulo(form.getNmTitulo());
        String conteudo = form.getTxConteudo() == null ? inicial(titulo) : conteudo(form.getTxConteudo());
        Long id = repository.inserir(u.getId(), t, titulo, conteudo);
        if (FLUXO.equals(t)) sincronizarCronograma(id, u.getId(), titulo, conteudo);
        return repository.buscar(id).orElseThrow(() -> new NaoEncontradoException(MSG_NAO_ENCONTRADO));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MapaMentalDto salvar(Long id, MapaMentalForm form) {
        if (form.getNrVersao() == null) throw new EntradaInvalidaException("Informe a versão (nrVersao)");
        MapaMentalDto atual = mapa(id, Acao.ESCRITA);
        UsuarioAutenticado u = autorizacao.exigir(modulo(atual.getCdTipo()), Acao.ESCRITA);
        String titulo = form.getNmTitulo() == null ? atual.getNmTitulo() : titulo(form.getNmTitulo());
        String conteudo = form.getTxConteudo() == null ? null : conteudo(form.getTxConteudo());
        if (repository.alterar(id, u.getId(), titulo, conteudo, form.getNrVersao()) == 0) {
            throw new ConflitoException("O mapa mudou em outro aparelho (ou foi alterado por outra pessoa). Recarregue para ver a versão mais nova.");
        }
        MapaMentalDto salvo = repository.buscar(id).orElseThrow(() -> new NaoEncontradoException(MSG_NAO_ENCONTRADO));
        if (FLUXO.equals(atual.getCdTipo())) sincronizarCronograma(id, atual.getIdDono(), titulo, salvo.getTxConteudo());
        salvo.setTxConteudo(null);
        return salvo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void excluir(Long id) {
        MapaMentalDto atual = mapa(id, Acao.ESCRITA);
        UsuarioAutenticado u = autorizacao.exigir(modulo(atual.getCdTipo()), Acao.ESCRITA);
        if (FLUXO.equals(atual.getCdTipo()) && !u.getId().equals(atual.getIdDono())) autorizacao.exigir(Modulo.FLUXO_ATIVIDADES, Acao.ADMIN);
        if (FLUXO.equals(atual.getCdTipo())) repository.excluirItensCronograma(repository.ligacoesCronograma(id).values());
        repository.excluir(id);
    }

    /** Leva ao Cronograma semanal as etapas com prazo: cria, atualiza ou apaga os itens ligados aos nós. */
    void sincronizarCronograma(Long idMapa, Long idDono, String titulo, String json) {
        if (json == null) return;
        List<EtapaCronograma> etapas = etapas(titulo, json);
        Map<String, Long> ligados = new HashMap<>(repository.ligacoesCronograma(idMapa));
        for (EtapaCronograma e : etapas) {
            Long idItem = ligados.remove(e.cdNo());
            if (idItem != null) {
                repository.alterarItemCronograma(idItem, e);
            } else {
                repository.ligarCronograma(idMapa, e.cdNo(), repository.inserirItemCronograma(idDono, e));
            }
        }
        repository.excluirItensCronograma(ligados.values());
    }

    private List<EtapaCronograma> etapas(String titulo, String json) {
        JsonNode raiz;
        try {
            raiz = mapper.readTree(json).path("raiz");
        } catch (JacksonException e) {
            return List.of();
        }
        List<EtapaCronograma> etapas = new ArrayList<>();
        Deque<JsonNode> fila = new ArrayDeque<>();
        fila.add(raiz);
        String tag = corta("Fluxo: " + titulo, 60);
        while (!fila.isEmpty() && etapas.size() < MAX_ETAPAS_CRONOGRAMA) {
            JsonNode n = fila.poll();
            n.path("filhos").forEach(fila::add);
            String cdNo = n.path("id").asString("");
            LocalDate prazo = data(n.path("prazo").asString(""));
            if (cdNo.isEmpty() || cdNo.length() > 40 || prazo == null) continue;
            String texto = n.path("texto").asString("").replaceAll("\\s+", " ").trim();
            String responsavel = n.path("responsavel").asString("").trim();
            String nota = n.path("nota").asString("").trim();
            StringBuilder obs = new StringBuilder("Fluxo de atividades: ").append(titulo);
            if (!responsavel.isEmpty()) obs.append(" · Responsável: ").append(responsavel);
            if (!nota.isEmpty()) obs.append(" · ").append(nota);
            etapas.add(new EtapaCronograma(cdNo, corta(texto.isEmpty() ? "Etapa" : texto, 200), prazo,
                    STATUS_CRONOGRAMA.getOrDefault(n.path("status").asString(""), "pendentes"), corta(obs.toString(), 1000), tag));
        }
        return etapas;
    }

    private static LocalDate data(String s) {
        if (s.length() != 10) return null;
        try {
            return LocalDate.parse(s);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String corta(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }
}
