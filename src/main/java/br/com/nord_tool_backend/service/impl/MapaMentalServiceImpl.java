package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.MapaMentalDto;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.MapaMentalForm;
import br.com.nord_tool_backend.repository.MapaMentalRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.MapaMentalService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Mapas mentais (FUNC-11). O mapa inteiro é um JSON (a tela desenha e calcula os layouts); o backend guarda,
 * confere o acesso e evita sobrescrever (nr_versao).
 * <ul>
 *   <li>LIVRE: pessoal; MAPAS_MENTAIS com LEITURA vê os seus, com ESCRITA cria e altera.</li>
 *   <li>FLUXO: da equipe; FLUXO_ATIVIDADES com LEITURA vê todos, com ESCRITA cria e altera; excluir o de outra
 *   pessoa exige ADMIN.</li>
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
        } catch (JsonProcessingException e) {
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
    public List<MapaMentalDto> listar(String tipo) {
        String t = tipo(tipo);
        UsuarioAutenticado u = autorizacao.exigir(modulo(t), Acao.LEITURA);
        return repository.listar(t, u.getId());
    }

    @Override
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
        salvo.setTxConteudo(null);
        return salvo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void excluir(Long id) {
        MapaMentalDto atual = mapa(id, Acao.ESCRITA);
        UsuarioAutenticado u = autorizacao.exigir(modulo(atual.getCdTipo()), Acao.ESCRITA);
        if (FLUXO.equals(atual.getCdTipo()) && !u.getId().equals(atual.getIdDono())) autorizacao.exigir(Modulo.FLUXO_ATIVIDADES, Acao.ADMIN);
        repository.excluir(id);
    }
}
