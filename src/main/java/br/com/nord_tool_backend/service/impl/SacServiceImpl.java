package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.SacChamadoDto;
import br.com.nord_tool_backend.dto.SacImagemDto;
import br.com.nord_tool_backend.dto.SacMensagemDto;
import br.com.nord_tool_backend.dto.SacNovidadesDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.SacRespostaForm;
import br.com.nord_tool_backend.repository.SacRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.NotificacaoService;
import br.com.nord_tool_backend.service.SacService;
import br.com.nord_tool_backend.storage.ArmazenamentoService;
import br.com.nord_tool_backend.storage.ArquivoDownload;
import br.com.nord_tool_backend.storage.ArquivoValidador;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * SAC: qualquer pessoa logada abre chamados (título, descrição, tipo e até {@value #MAX_IMAGENS} prints) e vê os dela;
 * quem tem ADMIN no módulo SAC (os administradores, pelo curinga) vê todos, responde e muda o status.
 * <p>
 * v6: o chamado tem uma conversa (quem abriu e os administradores escrevem mensagens); recusar exige o motivo;
 * salvar sem mudança não avisa de novo; quem administra é avisado de chamado novo e de reabertura; quem abriu pode
 * dizer "não resolveu" até {@value #PRAZO_REABRIR_DIAS} dias depois de resolvido; chamado respondido não é excluído.
 */
@Service
public class SacServiceImpl implements SacService {

    static final int MAX_IMAGENS = 6;
    static final int MAX_TITULO = 120;
    static final int MAX_DESCRICAO = 4000;
    static final int MAX_TELA = 200;
    /** v6: concluídos por página (a esteira vem sempre inteira). */
    static final int PAGINA_CONCLUIDOS = 300;
    /** v6: dias, depois de resolvido, em que quem abriu ainda pode dizer "não resolveu". */
    static final int PRAZO_REABRIR_DIAS = 7;
    static final String ABERTO = "ABERTO";
    static final String RESOLVIDO = "RESOLVIDO";
    static final String RECUSADO = "RECUSADO";
    static final String TIPO_PADRAO = "MELHORIA";
    static final List<String> TIPOS = Collections.unmodifiableList(Arrays.asList("ERRO", TIPO_PADRAO, "DUVIDA"));
    static final String MSG_RECUSA_SEM_MOTIVO = "Diga por que o chamado foi recusado";
    static final String MSG_JA_RESPONDIDO = "Chamado já respondido: use Recusar";
    private static final String NAO_ENCONTRADO = "Chamado não encontrado";

    private final SacRepository repository;
    private final AutorizacaoService autorizacao;
    private final ArmazenamentoService armazenamento;
    private final NotificacaoService notificacoes;
    private final Clock relogio;

    @Autowired
    public SacServiceImpl(SacRepository repository, AutorizacaoService autorizacao, ArmazenamentoService armazenamento,
                          NotificacaoService notificacoes) {
        this(repository, autorizacao, armazenamento, notificacoes, Clock.system(ZoneId.of("America/Sao_Paulo")));
    }

    SacServiceImpl(SacRepository repository, AutorizacaoService autorizacao, ArmazenamentoService armazenamento,
                   NotificacaoService notificacoes, Clock relogio) {
        this.repository = repository;
        this.autorizacao = autorizacao;
        this.armazenamento = armazenamento;
        this.notificacoes = notificacoes;
        this.relogio = relogio;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SacChamadoDto> listar(boolean todos) {
        UsuarioAutenticado u = quemLista(todos);
        Long dono = todos ? null : u.getId();
        // v6: a esteira inteira (nada aberto some por corte) e a primeira página dos concluídos.
        List<SacChamadoDto> lista = new ArrayList<>(repository.listar(dono));
        lista.addAll(repository.concluidos(dono, null, PAGINA_CONCLUIDOS));
        completar(lista);
        return lista;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SacChamadoDto> concluidos(boolean todos, Long antesDe) {
        UsuarioAutenticado u = quemLista(todos);
        List<SacChamadoDto> lista = repository.concluidos(todos ? null : u.getId(), antesDe, PAGINA_CONCLUIDOS);
        completar(lista);
        return lista;
    }

    private UsuarioAutenticado quemLista(boolean todos) {
        return todos ? autorizacao.exigir(Modulo.SAC, Acao.ADMIN) : autorizacao.exigirAutenticado();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SacChamadoDto abrir(String nmTitulo, String txDescricao, String txTela, String cdTipo, List<Anexo> anexos) {
        UsuarioAutenticado u = autorizacao.exigirAutenticado();
        String titulo = obrigatorio(nmTitulo, "Escreva um título para o chamado", MAX_TITULO, "O título");
        String descricao = obrigatorio(txDescricao, "Descreva o que precisa mudar", MAX_DESCRICAO, "A descrição");
        String tela = texto(txTela);
        if (tela != null && tela.length() > MAX_TELA) tela = tela.substring(0, MAX_TELA);
        String tipo = tipo(cdTipo);
        if (anexos.size() > MAX_IMAGENS) throw new EntradaInvalidaException("Envie no máximo " + MAX_IMAGENS + " imagens");
        Long id = repository.inserir(u.getId(), titulo, descricao, tela, tipo);
        int ordem = 1;
        for (Anexo a : anexos) {
            String formato = ArquivoValidador.validarImagem(a.nome, a.bytes);
            Long idArquivo = armazenamento.salvar(a.nome, formato, a.bytes);
            repository.inserirImagem(id, idArquivo, ordem++);
        }
        SacChamadoDto c = chamado(id);
        // P4-03: quem administra o SAC fica sabendo na hora (quem abriu não recebe o próprio aviso).
        notificacoes.sacAberto(c.getId(), c.getNmTitulo(), u);
        return c;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SacChamadoDto responder(Long id, SacRespostaForm form) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.SAC, Acao.ADMIN);
        String resposta = texto(form.getTxResposta());
        if (resposta != null && resposta.length() > MAX_DESCRICAO) throw new EntradaInvalidaException("A resposta deve ter no máximo " + MAX_DESCRICAO + " caracteres");
        SacChamadoDto antes = repository.buscar(id).orElseThrow(() -> new NaoEncontradoException(NAO_ENCONTRADO));
        String status = form.getCdStatus();
        boolean statusMudou = !Objects.equals(status, antes.getCdStatus());
        // P4-01: recusar exige o motivo (um chamado que já estava recusado pode ficar como está).
        if (RECUSADO.equals(status) && resposta == null && statusMudou) throw new EntradaInvalidaException(MSG_RECUSA_SEM_MOTIVO);
        boolean textoNovo = resposta != null && !resposta.equals(antes.getTxResposta());
        // P4-04: mesmo status e mesmo texto (clique duplo, duas abas): nada é gravado de novo e ninguém é avisado.
        boolean semMudanca = !statusMudou && !textoNovo;
        if (semMudanca) return completo(antes);
        if (repository.responder(id, status, textoNovo ? resposta : null, u.getId()) == 0) throw new NaoEncontradoException(NAO_ENCONTRADO);
        // P4-05: o texto entra na conversa; a coluna da última resposta continua sendo atualizada.
        if (textoNovo) repository.inserirMensagem(id, u.getId(), resposta);
        SacChamadoDto c = chamado(id);
        if (!u.getId().equals(c.getIdUsuario())) notificacoes.sacRespondido(c.getIdUsuario(), c.getId(), c.getNmTitulo(), c.getCdStatus(), u);
        return c;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SacChamadoDto enviarMensagem(Long id, String txMensagem) {
        UsuarioAutenticado u = autorizacao.exigirAutenticado();
        SacChamadoDto c = repository.buscar(id).orElseThrow(() -> new NaoEncontradoException(NAO_ENCONTRADO));
        boolean dono = u.getId().equals(c.getIdUsuario());
        boolean admin = u.acao(Modulo.SAC).atende(Acao.ADMIN);
        if (!dono && !admin) throw new NaoEncontradoException(NAO_ENCONTRADO);
        String mensagem = obrigatorio(txMensagem, "Escreva a mensagem", MAX_DESCRICAO, "A mensagem");
        if (!admin) {
            if (RESOLVIDO.equals(c.getCdStatus())) throw new NegocioException("Chamado resolvido: use \"Não resolveu\" para reabrir");
            if (RECUSADO.equals(c.getCdStatus())) throw new NegocioException("Chamado recusado: abra um chamado novo se precisar");
        }
        completar(Collections.singletonList(c));
        // Clique duplo ou duas abas: a mesma mensagem da mesma pessoa logo em seguida não entra duas vezes.
        if (repetida(c.getMensagens(), u.getId(), mensagem)) return c;
        repository.inserirMensagem(id, u.getId(), mensagem);
        // Mensagem de quem administra é resposta: vira a última resposta e marca novidade para quem abriu.
        if (!dono) repository.responder(id, c.getCdStatus(), mensagem, u.getId());
        notificacoes.sacMensagem(c.getIdUsuario(), c.getId(), c.getNmTitulo(), mensagem, u);
        return chamado(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SacChamadoDto reabrir(Long id, String txMotivo) {
        UsuarioAutenticado u = autorizacao.exigirAutenticado();
        SacChamadoDto c = repository.buscar(id).orElseThrow(() -> new NaoEncontradoException(NAO_ENCONTRADO));
        if (!u.getId().equals(c.getIdUsuario())) throw new NaoEncontradoException(NAO_ENCONTRADO);
        if (!RESOLVIDO.equals(c.getCdStatus())) throw new NegocioException("Só dá para reabrir um chamado resolvido");
        if (!dentroDoPrazo(c)) {
            throw new NegocioException("Passaram os " + PRAZO_REABRIR_DIAS + " dias para reabrir: abra um chamado novo");
        }
        String motivo = obrigatorio(txMotivo, "Diga o que não resolveu", MAX_DESCRICAO, "O motivo");
        if (repository.reabrir(id) == 0) throw new NegocioException("Só dá para reabrir um chamado resolvido");
        repository.inserirMensagem(id, u.getId(), motivo);
        notificacoes.sacReaberto(c.getId(), c.getNmTitulo(), u);
        return chamado(id);
    }

    /** Resolvido há até {@link #PRAZO_REABRIR_DIAS} dias (a última atualização dos administradores é a resolução). */
    private boolean dentroDoPrazo(SacChamadoDto c) {
        LocalDateTime resolvido = c.getDhAtualizacao();
        return resolvido == null || !resolvido.plusDays(PRAZO_REABRIR_DIAS).isBefore(LocalDateTime.now(relogio));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void excluir(Long id) {
        UsuarioAutenticado u = autorizacao.exigirAutenticado();
        SacChamadoDto c = repository.buscar(id).orElseThrow(() -> new NaoEncontradoException(NAO_ENCONTRADO));
        boolean admin = u.acao(Modulo.SAC).atende(Acao.ADMIN);
        if (!admin) {
            if (!c.getIdUsuario().equals(u.getId())) throw new NaoEncontradoException(NAO_ENCONTRADO);
            if (!ABERTO.equals(c.getCdStatus()) || respondido(c)) throw new NegocioException("Só dá para excluir um chamado que ainda não foi atendido");
        } else if (respondido(c)) {
            // P4-07: chamado respondido é registro do que foi pedido e decidido; o caminho é recusar com o motivo.
            throw new NegocioException(MSG_JA_RESPONDIDO);
        }
        List<Long> arquivos = repository.arquivos(id);
        repository.excluir(id);
        arquivos.forEach(armazenamento::apagar);
    }

    /** Algum administrador já respondeu ou mudou o status. */
    private static boolean respondido(SacChamadoDto c) {
        return c.getIdUsuarioResposta() != null || c.getTxResposta() != null;
    }

    @Override
    @Transactional(readOnly = true)
    public ArquivoDownload baixarImagem(Long idImagem) {
        UsuarioAutenticado u = autorizacao.exigirAutenticado();
        SacImagemDto i = repository.imagem(idImagem).orElseThrow(() -> new NaoEncontradoException("Imagem não encontrada"));
        if (!i.getIdUsuario().equals(u.getId()) && !u.acao(Modulo.SAC).atende(Acao.ADMIN)) {
            throw new AcessoNegadoException("Você não tem permissão para esta ação");
        }
        // O arquivo da imagem nunca muda: o id serve de versão para o cache.
        return new ArquivoDownload(armazenamento.abrir(i.getIdArquivo()), i.getIdArquivo());
    }

    @Override
    @Transactional(readOnly = true)
    public SacNovidadesDto novidades() {
        UsuarioAutenticado u = autorizacao.exigirAutenticado();
        SacNovidadesDto n = new SacNovidadesDto();
        n.setChamados(repository.novidades(u.getId()));
        n.setAbertos(u.acao(Modulo.SAC).atende(Acao.ADMIN) ? repository.abertos() : null);
        return n;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void marcarVistos(List<Long> ids) {
        UsuarioAutenticado u = autorizacao.exigirAutenticado();
        if (ids == null || ids.isEmpty()) return;
        if (ids.size() > 300) throw new EntradaInvalidaException("Muitos chamados de uma vez");
        repository.marcarVistos(u.getId(), ids);
    }

    private SacChamadoDto chamado(Long id) {
        return completo(repository.buscar(id).orElseThrow(() -> new NaoEncontradoException(NAO_ENCONTRADO)));
    }

    private SacChamadoDto completo(SacChamadoDto c) {
        completar(Collections.singletonList(c));
        return c;
    }

    /** Prints e conversa de cada chamado, com uma consulta de cada para a lista toda. */
    private void completar(List<SacChamadoDto> lista) {
        List<Long> ids = lista.stream().map(SacChamadoDto::getId).collect(Collectors.toList());
        Map<Long, List<Long>> imagens = repository.imagens(ids).stream()
                .collect(Collectors.groupingBy(SacImagemDto::getIdChamado, Collectors.mapping(SacImagemDto::getId, Collectors.toList())));
        Map<Long, List<SacMensagemDto>> mensagens = repository.mensagens(ids).stream()
                .collect(Collectors.groupingBy(SacMensagemDto::getIdChamado));
        for (SacChamadoDto c : lista) {
            c.setImagens(imagens.getOrDefault(c.getId(), new ArrayList<>()));
            List<SacMensagemDto> conversa = new ArrayList<>(mensagens.getOrDefault(c.getId(), Collections.emptyList()));
            // Resposta de antes da conversa (sem a carga do banco): aparece como a primeira mensagem, nada se perde.
            if (conversa.isEmpty() && c.getTxResposta() != null) conversa.add(respostaAntiga(c));
            c.setMensagens(conversa);
        }
    }

    private static SacMensagemDto respostaAntiga(SacChamadoDto c) {
        SacMensagemDto m = new SacMensagemDto();
        m.setIdChamado(c.getId());
        m.setIdUsuario(c.getIdUsuarioResposta());
        m.setNmUsuario(c.getNmUsuarioResposta());
        m.setTxMensagem(c.getTxResposta());
        m.setDhEnvio(c.getDhAtualizacao());
        return m;
    }

    private static boolean repetida(List<SacMensagemDto> conversa, Long idUsuario, String texto) {
        if (conversa.isEmpty()) return false;
        SacMensagemDto ultima = conversa.get(conversa.size() - 1);
        return Objects.equals(ultima.getIdUsuario(), idUsuario) && texto.equals(ultima.getTxMensagem());
    }

    private static String tipo(String cdTipo) {
        String t = texto(cdTipo);
        if (t == null) return TIPO_PADRAO;
        String maiusculo = t.toUpperCase(Locale.ROOT);
        if (!TIPOS.contains(maiusculo)) throw new EntradaInvalidaException("Tipo inválido: use erro, melhoria ou dúvida");
        return maiusculo;
    }

    private static String texto(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private static String obrigatorio(String s, String vazio, int max, String rotulo) {
        String t = texto(s);
        if (t == null) throw new EntradaInvalidaException(vazio);
        if (t.length() > max) throw new EntradaInvalidaException(rotulo + " deve ter no máximo " + max + " caracteres");
        return t;
    }
}
