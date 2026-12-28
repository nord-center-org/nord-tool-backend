package br.com.nord_tool_backend.service.impl;

import org.springframework.transaction.annotation.Transactional;
import br.com.nord_tool_backend.dto.LugiaAssistenteDto;
import br.com.nord_tool_backend.dto.LugiaConversaDto;
import br.com.nord_tool_backend.dto.LugiaMensagemDto;
import br.com.nord_tool_backend.dto.LugiaModeloDto;
import br.com.nord_tool_backend.dto.LugiaModelosDto;
import br.com.nord_tool_backend.dto.LugiaPessoaDto;
import br.com.nord_tool_backend.dto.LugiaParteDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.LugiaAnexoForm;
import br.com.nord_tool_backend.form.LugiaAssistenteForm;
import br.com.nord_tool_backend.form.LugiaChatForm;
import br.com.nord_tool_backend.form.LugiaTituloForm;
import br.com.nord_tool_backend.repository.LugiaRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.BlocoAssistenteService;
import br.com.nord_tool_backend.service.LugiaService;
import br.com.nord_tool_backend.service.LugiaTempoRealService;
import br.com.nord_tool_backend.service.lugia.LugiaAgenteClient;
import br.com.nord_tool_backend.service.lugia.LugiaFalhaException;
import br.com.nord_tool_backend.service.lugia.LugiaIaProvider;
import br.com.nord_tool_backend.service.lugia.LugiaProperties;
import br.com.nord_tool_backend.service.lugia.LugiaProvedoresCompativeis;
import br.com.nord_tool_backend.service.lugia.LugiaResposta;
import br.com.nord_tool_backend.service.lugia.LugiaSaida;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Lugia. Conversas são do usuário logado; o histórico fica num formato neutro para trocar de provedor no meio
 * da conversa. O modo "agente" (executar no NordTool) exige ADMIN no módulo LUGIA. O modelo "automatico" percorre
 * os provedores gratuitos e passa para o próximo quando um deles atinge o limite antes de começar a responder.
 */
@Service @Slf4j
public class LugiaServiceImpl implements LugiaService {

    static final String MODO_AGENTE = "agente";
    static final String PROVEDOR_AGENTE = "agente";
    static final String AUTOMATICO = "automatico";
    static final String MSG_SEM_DADOS_PESSOAIS = "Este modelo não recebe dados pessoais, e esta conversa tem ou já teve anexo ou cadernos. "
            + "Para usar este modelo, abra uma conversa nova, sem anexos e fora dos cadernos.";
    /** Chat dos cadernos (Bloco de notas v4): o Bloco de notas da pessoa vai junto no prompt de sistema. */
    static final String CONTEXTO_CADERNOS = "cadernos";
    static final String PREFIXO_CADERNOS = "Cadernos · ";
    /** v7: o chat de sempre, com IA (o seletor Lugia/Rodolfo manda isto ou nada). */
    static final String ASSISTENTE_LUGIA = "lugia";
    /** Pausa de um modelo que falhou sem o provedor dizer por quanto tempo esperar. */
    static final long PAUSA_PADRAO_SEGUNDOS = 60;
    static final long PAUSA_MAXIMA_SEGUNDOS = 24 * 60 * 60;
    static final int MAX_ANEXOS = 5;
    static final List<String> MIMES_IMAGEM = Arrays.asList("image/png", "image/jpeg", "image/webp", "image/gif");
    private static final Pattern BASE64 = Pattern.compile("^[A-Za-z0-9+/]+={0,2}$");
    private static final Pattern PREFIXO_DATA_URL = Pattern.compile("^data:[^;]+;base64,");

    private final LugiaRepository repository;
    private final AutorizacaoService autorizacao;
    private final List<LugiaIaProvider> provedores;
    private final LugiaAgenteClient agente;
    private final LugiaProperties props;
    private final BlocoAssistenteService blocoAssistente;
    private final Clock clock;
    /** v8: aviso na hora para a tela aberta e notificação para o outro lado nas conversas com pessoa. */
    private final LugiaTempoRealService tempoReal;
    /** Modelo (provedor:modelo) → até quando fica no fim da fila do modo Automático. Só em memória: some no restart. */
    private final Map<String, Instant> pausados = new ConcurrentHashMap<>();

    /** Os provedores com classe própria e, depois deles, os de LUGIA_PROVEDORES_COMPATIVEIS (SPEC-10 E02). */
    @Autowired
    public LugiaServiceImpl(LugiaRepository repository, AutorizacaoService autorizacao, List<LugiaIaProvider> provedores,
                            LugiaProvedoresCompativeis compativeis, LugiaAgenteClient agente, LugiaProperties props,
                            BlocoAssistenteService blocoAssistente, Clock clock, LugiaTempoRealService tempoReal) {
        this(repository, autorizacao, juntar(provedores, compativeis.provedores()), agente, props, blocoAssistente, clock, tempoReal);
    }

    public LugiaServiceImpl(LugiaRepository repository, AutorizacaoService autorizacao, List<LugiaIaProvider> provedores,
                            LugiaAgenteClient agente, LugiaProperties props, BlocoAssistenteService blocoAssistente, Clock clock,
                            LugiaTempoRealService tempoReal) {
        this.repository = repository;
        this.autorizacao = autorizacao;
        this.provedores = provedores;
        this.agente = agente;
        this.props = props;
        this.blocoAssistente = blocoAssistente;
        this.clock = clock;
        this.tempoReal = tempoReal;
    }

    static List<LugiaIaProvider> juntar(List<LugiaIaProvider> fixos, List<? extends LugiaIaProvider> compativeis) {
        List<LugiaIaProvider> todos = new ArrayList<>(fixos);
        todos.addAll(compativeis);
        return Collections.unmodifiableList(todos);
    }

    @Override
    public LugiaModelosDto modelos() {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.LUGIA, Acao.LEITURA);
        List<LugiaModeloDto> modelos = new ArrayList<>();
        if (!cadeiaAutomatico().isEmpty()) {
            modelos.add(new LugiaModeloDto(AUTOMATICO, AUTOMATICO, "Automático · troca sozinho entre as IAs gratuitas", "Automático", true));
        }
        for (LugiaIaProvider p : provedores) {
            if (!p.disponivel()) continue;
            for (String m : p.modelos()) modelos.add(new LugiaModeloDto(p.id(), m, p.nome() + " · " + m, p.nome(), p.aceitaDadosPessoais(m)));
        }
        Acao nivel = u.acao(Modulo.LUGIA);
        return new LugiaModelosDto(modelos, nivel.name(), nivel.atende(Acao.ADMIN) && agente.disponivel());
    }

    @Override
    @Transactional(readOnly = true)
    public List<LugiaConversaDto> conversas() {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.LUGIA, Acao.LEITURA);
        return repository.listarConversas(u.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public List<LugiaPessoaDto> pessoas() {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.LUGIA, Acao.LEITURA);
        return repository.pessoas(u.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public List<LugiaAssistenteDto> assistentes() {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.LUGIA, Acao.LEITURA);
        boolean admin = u.acao(Modulo.LUGIA).atende(Acao.ADMIN);
        List<LugiaAssistenteDto> lista = repository.assistentes();
        for (LugiaAssistenteDto a : lista) {
            a.setDisponivel(a.getIdUsuario() != null);
            a.setSouEu(u.getId().equals(a.getIdUsuario()));
            // Quem responde pela ficha só aparece para quem administra a Lugia.
            if (!admin) {
                a.setIdUsuario(null);
                a.setNmUsuario(null);
            }
        }
        return lista;
    }

    @Override
    public LugiaAssistenteDto ligarAssistente(String codigo, LugiaAssistenteForm form) {
        autorizacao.exigir(Modulo.LUGIA, Acao.ADMIN);
        Long idUsuario = form == null ? null : form.getIdUsuario();
        List<LugiaAssistenteDto> lista = repository.assistentes();
        LugiaAssistenteDto ficha = lista.stream().filter(a -> a.getCodigo().equals(codigo)).findFirst()
                .orElseThrow(() -> new NaoEncontradoException("Assistente não encontrado."));
        if (idUsuario != null) {
            if (!repository.usuarioApto(idUsuario)) throw new EntradaInvalidaException("Escolha um usuário ativo e aprovado.");
            boolean emOutra = lista.stream().anyMatch(a -> !a.getCodigo().equals(codigo) && idUsuario.equals(a.getIdUsuario()));
            if (emOutra) throw new EntradaInvalidaException("Este usuário já responde por outro assistente.");
        }
        if (!repository.ligarAssistente(codigo, idUsuario)) throw new NaoEncontradoException("Assistente não encontrado.");
        return assistentes().stream().filter(a -> a.getCodigo().equals(ficha.getCodigo())).findFirst().orElse(ficha);
    }

    @Override
    public List<LugiaMensagemDto> mensagens(Long idConversa) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.LUGIA, Acao.LEITURA);
        LugiaConversaDto conversa = conversaDoUsuario(u, idConversa);
        // v5: abrir a conversa com uma pessoa conta como leitura (o outro lado vê "lida").
        if (conversa.getIdPessoa() != null) repository.marcarLida(idConversa, u.getId());
        return repository.mensagens(idConversa).stream()
                .map(m -> {
                    LugiaMensagemDto t = new LugiaMensagemDto(m.getPapel(), m.getProvedor(), paraTela(m.getPartes()), null);
                    t.setIdAutor(m.getIdAutor());
                    t.setNmAutor(m.getNmAutor());
                    t.setCriadaEm(m.getCriadaEm());
                    t.setAssistente(m.getAssistente());
                    return t;
                })
                .collect(Collectors.toList());
    }

    @Override
    public void renomear(Long idConversa, LugiaTituloForm form) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.LUGIA, Acao.LEITURA);
        if (!repository.renomear(u.getId(), idConversa, form.getTitulo().trim())) throw naoEncontrada();
    }

    @Override
    public void excluir(Long idConversa) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.LUGIA, Acao.LEITURA);
        if (!repository.excluir(u.getId(), idConversa)) throw naoEncontrada();
    }

    @Override
    public void conversar(LugiaChatForm form, LugiaSaida saida) {
        boolean modoAgente = MODO_AGENTE.equals(form.getModo());
        UsuarioAutenticado u = autorizacao.exigir(Modulo.LUGIA, modoAgente ? Acao.ADMIN : Acao.LEITURA);

        // v5: conversa com uma pessoa (nova ou já existente) não passa por nenhuma IA.
        LugiaConversaDto existente = form.getIdConversa() == null ? null : conversaDoUsuario(u, form.getIdConversa());
        // v7: conversa nova com um assistente humano (ex.: Rodolfo): é uma conversa com a pessoa que responde por ele.
        LugiaAssistenteDto assistente = existente == null ? assistenteDoPedido(u, form.getAssistente()) : null;
        if (existente != null ? existente.getIdPessoa() != null : form.getIdPessoa() != null || assistente != null) {
            if (modoAgente) throw new EntradaInvalidaException("A conversa com uma pessoa não usa o modo executar.");
            conversarComPessoa(u, existente, form, assistente, saida);
            return;
        }

        boolean automatico = !modoAgente && AUTOMATICO.equals(form.getModelo());
        boolean cadernos = !modoAgente && CONTEXTO_CADERNOS.equals(form.getContexto());
        List<LugiaMensagemDto> historico = new ArrayList<>();
        if (existente != null) historico.addAll(repository.mensagens(existente.getId()));
        // SPEC-10 E03: anexo agora ou antes, chat dos cadernos, ou conversa já marcada. Vale até o fim da conversa.
        boolean sensivel = !modoAgente && (cadernos || form.getAnexos() != null && !form.getAnexos().isEmpty() || temAnexo(historico)
                || existente != null && Boolean.TRUE.equals(existente.getDadoSensivel()));
        List<Opcao> opcoes = Collections.emptyList();
        if (modoAgente) {
            if (!agente.disponivel()) {
                throw new NegocioException("LUGIA_AGENTE_INDISPONIVEL", "O agente ainda não foi configurado no servidor (ANTHROPIC_API_KEY e LUGIA_GITHUB_TOKEN).");
            }
        } else {
            opcoes = automatico ? cadeiaAutomatico()
                    : provedorDo(form.getModelo()).map(p -> Collections.singletonList(new Opcao(p, form.getModelo()))).orElse(Collections.emptyList());
            if (opcoes.isEmpty()) throw new EntradaInvalidaException("Modelo indisponível.");
            if (sensivel) {
                if (!automatico && !opcoes.get(0).aceitaDadosPessoais()) throw new EntradaInvalidaException(MSG_SEM_DADOS_PESSOAIS);
                opcoes = opcoes.stream().filter(Opcao::aceitaDadosPessoais).collect(Collectors.toList());
                if (opcoes.isEmpty()) {
                    throw new EntradaInvalidaException("Nenhuma IA gratuita que recebe dados pessoais está disponível agora; escolha outro modelo.");
                }
            }
        }

        List<LugiaParteDto> partes = partes(form);
        String texto = form.getTexto() == null ? "" : form.getTexto();
        String promptSistema = cadernos ? sistema() + "\n\n" + blocoAssistente.contexto(texto, form.getTipoAberto(), form.getIdAberto()) : sistema();

        LugiaConversaDto conversa;
        if (existente != null) {
            conversa = existente;
        } else {
            conversa = new LugiaConversaDto();
            conversa.setTitulo((cadernos ? PREFIXO_CADERNOS : "") + tituloInicial(texto, partes));
            conversa.setId(repository.criarConversa(u.getId(), conversa.getTitulo()));
        }
        if (sensivel && !Boolean.TRUE.equals(conversa.getDadoSensivel())) {
            repository.marcarDadoSensivel(conversa.getId());
            conversa.setDadoSensivel(true);
        }
        LugiaMensagemDto daVez = new LugiaMensagemDto(LugiaMensagemDto.USUARIO, null, partes, null);
        repository.adicionarMensagem(conversa.getId(), daVez, null, null, null);
        historico.add(daVez);
        if (automatico) opcoes = emOrdemDeTentativa(opcoes, temAnexo(historico));

        saida.abrir();
        saida.conversa(conversa.getId());
        StringBuilder recebido = new StringBuilder();
        String provedorId = modoAgente ? PROVEDOR_AGENTE : opcoes.get(0).provedor.id();
        String modelo = modoAgente ? props.getModeloAgente() : opcoes.get(0).modelo;
        try {
            LugiaResposta resposta;
            if (modoAgente) {
                String sessao = conversa.getSessaoAgente();
                if (sessao == null || sessao.isEmpty()) {
                    sessao = agente.criarSessao(conversa.getTitulo());
                    repository.definirSessaoAgente(conversa.getId(), sessao);
                }
                resposta = agente.executar(sessao, partes, new SaidaQueAcumula(saida, recebido));
            } else {
                resposta = null;
                for (int i = 0; resposta == null; i++) {
                    Opcao opcao = opcoes.get(i);
                    provedorId = opcao.provedor.id();
                    modelo = opcao.modelo;
                    if (automatico) saida.provedor(provedorId, modelo);
                    try {
                        resposta = opcao.provedor.conversar(modelo, promptSistema, historico, delta -> {
                            recebido.append(delta);
                            saida.texto(delta);
                        });
                    } catch (LugiaFalhaException e) {
                        // Só troca antes do primeiro pedaço: depois disso a pessoa já está lendo esta resposta.
                        if (recebido.length() > 0 || Thread.currentThread().isInterrupted()) throw e;
                        pausar(opcao, e);
                        if (!automatico) throw e;
                        if (i == opcoes.size() - 1) {
                            throw new LugiaFalhaException("Todas as IAs gratuitas estão no limite agora. Tente de novo em alguns minutos ou escolha outro modelo.", e);
                        }
                        log.info("Lugia automático: {} ({}) falhou, tentando o próximo", opcao.chave(), e.getMessage());
                        LugiaIaProvider proximo = opcoes.get(i + 1).provedor;
                        saida.ferramenta(opcao.provedor.nome() + " indisponível agora; passando para "
                                + (proximo == opcao.provedor ? "outro modelo do " + proximo.nome() : proximo.nome()));
                    }
                }
            }
            gravarResposta(conversa.getId(), provedorId, modelo, resposta.getTexto(), resposta.getNativo(),
                    resposta.getTokensEntrada(), resposta.getTokensSaida());
            saida.fim(resposta.getMotivo());
        } catch (LugiaFalhaException e) {
            // Guarda o que já chegou: a pessoa vê a resposta parcial ao reabrir a conversa.
            gravarResposta(conversa.getId(), provedorId, modelo, recebido.toString(), null, null, null);
            saida.erro(e.getMessage());
        }
    }

    @Override
    public String responderUmaVez(String sistema, String texto) {
        List<Opcao> opcoes = emOrdemDeTentativa(cadeiaAutomatico(), false);
        if (opcoes.isEmpty()) throw new NegocioException("LUGIA_INDISPONIVEL", "A Lugia não tem nenhuma IA gratuita configurada no servidor.");
        List<LugiaMensagemDto> historico = Collections.singletonList(
                new LugiaMensagemDto(LugiaMensagemDto.USUARIO, null, Collections.singletonList(LugiaParteDto.texto(texto)), null));
        for (Opcao opcao : opcoes) {
            try {
                return opcao.provedor.conversar(opcao.modelo, sistema, historico, delta -> { }).getTexto();
            } catch (LugiaFalhaException e) {
                pausar(opcao, e);
                log.info("Lugia (uma vez): {} ({}) falhou, tentando o próximo", opcao.chave(), e.getMessage());
            }
        }
        throw new NegocioException("LUGIA_LIMITE", "Todas as IAs gratuitas estão no limite agora. Tente de novo em alguns minutos.");
    }

    private void gravarResposta(Long idConversa, String provedor, String modelo, String texto, String nativo,
                                Integer tokensEntrada, Integer tokensSaida) {
        if ((texto == null || texto.isEmpty()) && nativo == null) return;
        List<LugiaParteDto> partes = new ArrayList<>();
        partes.add(LugiaParteDto.texto(texto == null ? "" : texto));
        repository.adicionarMensagem(idConversa, new LugiaMensagemDto(LugiaMensagemDto.ASSISTENTE, provedor, partes, nativo),
                modelo, tokensEntrada, tokensSaida);
    }

    /** Estável entre as mensagens (sem data/hora) para aproveitar o cache de prompt dos provedores. */
    static String sistema() {
        return String.join("\n",
                "Você é a Lugia, assistente de IA integrada ao NordTool, sistema de gestão de obras e entregas da Nord.",
                "Responda em português do Brasil, de forma direta e útil. Use Markdown quando ajudar a leitura.",
                "Quando não souber algo sobre os dados do NordTool, diga isso em vez de inventar.",
                "Imagens anexadas costumam ser prints de telas do NordTool.");
    }

    /**
     * Modelos gratuitos disponíveis, na ordem de LUGIA_CADEIA_AUTOMATICO ou, sem ela, na ordem dos provedores.
     * Ids da cadeia que não estiverem disponíveis (sem chave, fora da lista do provedor) são ignorados.
     */
    List<Opcao> cadeiaAutomatico() {
        List<Opcao> gratuitos = new ArrayList<>();
        for (LugiaIaProvider p : provedores) {
            if (!p.disponivel() || !p.gratuito()) continue;
            for (String m : p.modelos()) gratuitos.add(new Opcao(p, m));
        }
        List<String> ordem = props.getCadeiaAutomatico();
        if (ordem.isEmpty()) return gratuitos;
        List<Opcao> cadeia = new ArrayList<>();
        for (String id : ordem) {
            gratuitos.stream().filter(o -> o.modelo.equals(id) && !cadeia.contains(o)).findFirst().ifPresent(cadeia::add);
        }
        return cadeia;
    }

    /**
     * Pausados vão para o fim (ainda são tentados se todos estiverem pausados). Com anexo na conversa, quem lê
     * imagem e PDF vem antes. A ordem configurada vale dentro de cada grupo.
     */
    List<Opcao> emOrdemDeTentativa(List<Opcao> cadeia, boolean comAnexo) {
        Instant agora = clock.instant();
        List<Opcao> ordem = new ArrayList<>(cadeia);
        ordem.sort(Comparator.<Opcao>comparingInt(o -> pausados.getOrDefault(o.chave(), Instant.MIN).isAfter(agora) ? 1 : 0)
                .thenComparingInt(o -> comAnexo && !o.provedor.leAnexos() ? 1 : 0));
        return ordem;
    }

    private void pausar(Opcao opcao, LugiaFalhaException e) {
        long segundos = e.getPausaSegundos() > 0 ? Math.min(e.getPausaSegundos(), PAUSA_MAXIMA_SEGUNDOS) : PAUSA_PADRAO_SEGUNDOS;
        pausados.put(opcao.chave(), clock.instant().plusSeconds(segundos));
    }

    private static boolean temAnexo(List<LugiaMensagemDto> historico) {
        return historico.stream().filter(m -> !LugiaMensagemDto.ASSISTENTE.equals(m.getPapel()))
                .flatMap(m -> m.getPartes().stream()).anyMatch(p -> !LugiaParteDto.TEXTO.equals(p.getTipo()));
    }

    private Optional<LugiaIaProvider> provedorDo(String modelo) {
        if (modelo == null) return Optional.empty();
        return provedores.stream().filter(p -> p.disponivel() && p.modelos().contains(modelo)).findFirst();
    }

    /** Anexos validados (imagem ou PDF, até 5, tamanho máximo) seguidos do texto. */
    List<LugiaParteDto> partes(LugiaChatForm form) {
        List<LugiaAnexoForm> anexos = form.getAnexos() == null ? new ArrayList<>() : form.getAnexos();
        if (anexos.size() > MAX_ANEXOS) throw new EntradaInvalidaException("Envie no máximo " + MAX_ANEXOS + " anexos por mensagem.");
        List<LugiaParteDto> partes = new ArrayList<>();
        for (LugiaAnexoForm a : anexos) {
            String rotulo = a.getNome() == null ? "anexo" : a.getNome();
            String base64 = a.getBase64() == null ? "" : PREFIXO_DATA_URL.matcher(a.getBase64()).replaceFirst("");
            if (base64.isEmpty() || !BASE64.matcher(base64).matches()) throw new EntradaInvalidaException(rotulo + ": conteúdo inválido.");
            if (bytesBase64(base64) > props.getAnexoMaxBytes()) {
                throw new EntradaInvalidaException(rotulo + ": maior que " + props.getAnexoMaxBytes() / 1024 / 1024 + " MB.");
            }
            if (MIMES_IMAGEM.contains(a.getMime())) {
                partes.add(new LugiaParteDto(LugiaParteDto.IMAGEM, null, a.getMime(), base64, a.getNome()));
            } else if ("application/pdf".equals(a.getMime())) {
                partes.add(new LugiaParteDto(LugiaParteDto.PDF, null, null, base64, a.getNome()));
            } else {
                throw new EntradaInvalidaException(rotulo + ": tipo não suportado (use PNG, JPEG, WEBP, GIF ou PDF).");
            }
        }
        String texto = form.getTexto() == null ? "" : form.getTexto();
        if (!texto.trim().isEmpty()) partes.add(LugiaParteDto.texto(texto));
        if (partes.isEmpty()) throw new EntradaInvalidaException("Escreva uma mensagem ou anexe um arquivo.");
        return partes;
    }

    static long bytesBase64(String base64) {
        int preenchimento = base64.endsWith("==") ? 2 : base64.endsWith("=") ? 1 : 0;
        return (long) base64.length() * 3 / 4 - preenchimento;
    }

    static String tituloInicial(String texto, List<LugiaParteDto> partes) {
        String limpo = texto.replaceAll("\\s+", " ").trim();
        if (!limpo.isEmpty()) return limpo.length() > 60 ? limpo.substring(0, 57) + "..." : limpo;
        return partes.stream().filter(p -> p.getNome() != null).map(LugiaParteDto::getNome).findFirst().orElse("Nova conversa");
    }

    /** Para a tela: tira o base64 dos anexos (pesado) e mantém só o que identifica o arquivo. */
    static List<LugiaParteDto> paraTela(List<LugiaParteDto> partes) {
        return partes.stream()
                .map(p -> LugiaParteDto.TEXTO.equals(p.getTipo()) ? p : new LugiaParteDto(p.getTipo(), null, p.getMime(), null, p.getNome()))
                .collect(Collectors.toList());
    }

    /**
     * v5: grava a mensagem na conversa com a pessoa e avisa a tela, sem chamar IA (sem custo). Quem escreve pode ser o
     * dono ou a pessoa; a conversa fica lida para quem escreveu.
     */
    private void conversarComPessoa(UsuarioAutenticado u, LugiaConversaDto existente, LugiaChatForm form, LugiaAssistenteDto assistente,
                                    LugiaSaida saida) {
        List<LugiaParteDto> partes = partes(form);
        Long idConversa;
        Long idDestino;
        // v7: quem escreve pelo assistente (a pessoa ligada à ficha) grava a mensagem como resposta dele.
        String respondeComo = null;
        if (existente != null) {
            idConversa = existente.getId();
            if (existente.getAssistente() != null && u.getId().equals(existente.getIdPessoa())) respondeComo = existente.getAssistente();
            idDestino = u.getId().equals(existente.getIdDono()) ? existente.getIdPessoa() : existente.getIdDono();
        } else {
            Long idPessoa = assistente != null ? assistente.getIdUsuario() : form.getIdPessoa();
            if (idPessoa.equals(u.getId())) throw new EntradaInvalidaException("Escolha outra pessoa para conversar.");
            LugiaPessoaDto pessoa = repository.pessoas(u.getId()).stream().filter(p -> p.getId().equals(idPessoa)).findFirst()
                    .orElseThrow(() -> new EntradaInvalidaException("Pessoa indisponível para conversar."));
            String texto = form.getTexto() == null ? "" : form.getTexto();
            String nome = assistente != null ? assistente.getNome() : pessoa.getNome();
            idConversa = repository.criarConversaComPessoa(u.getId(), nome + " · " + tituloInicial(texto, partes), idPessoa,
                    assistente != null ? assistente.getCodigo() : null);
            idDestino = idPessoa;
        }
        LugiaMensagemDto mensagem = new LugiaMensagemDto(LugiaMensagemDto.PESSOA, null, partes, null);
        mensagem.setIdAutor(u.getId());
        mensagem.setAssistente(respondeComo);
        repository.adicionarMensagem(idConversa, mensagem, null, null, null);
        repository.marcarLida(idConversa, u.getId());
        saida.abrir();
        saida.conversa(idConversa);
        saida.fim("pessoa");
        // v8: o outro lado recebe na hora (tela aberta) e a notificação no celular.
        tempoReal.mensagemNova(idConversa, idDestino, nomeDoAssistente(respondeComo), trechoDoAviso(form.getTexto()), u);
    }

    /** v8: nome mostrado na notificação quando a pessoa responde como um assistente (ex.: Rodolfo). */
    private String nomeDoAssistente(String codigo) {
        if (codigo == null) return null;
        return repository.assistentes().stream().filter(a -> codigo.equals(a.getCodigo())).map(LugiaAssistenteDto::getNome)
                .findFirst().orElse(null);
    }

    /** v8: começo do texto para a notificação (sem o texto inteiro, que pode ser longo). */
    static String trechoDoAviso(String texto) {
        if (texto == null) return null;
        String t = texto.trim().replaceAll("\\s+", " ");
        return t.length() <= 140 ? t : t.substring(0, 139) + "…";
    }

    /**
     * v7: o assistente humano pedido no chat (ex.: rodolfo). {@code null} ou "lugia" é o chat com IA.
     * Recusa quando a ficha não existe, não tem login ligado ou é a própria pessoa que pede.
     */
    private LugiaAssistenteDto assistenteDoPedido(UsuarioAutenticado u, String codigo) {
        if (codigo == null || codigo.isEmpty() || ASSISTENTE_LUGIA.equals(codigo)) return null;
        LugiaAssistenteDto a = repository.assistentes().stream().filter(x -> codigo.equals(x.getCodigo())).findFirst()
                .orElseThrow(() -> new EntradaInvalidaException("Assistente indisponível."));
        if (a.getIdUsuario() == null) {
            throw new NegocioException("LUGIA_ASSISTENTE_SEM_LOGIN", a.getNome()
                    + " ainda não está ligado a um login do NordTool. Um administrador da Lugia liga em Lugia, no botão ao lado de " + a.getNome() + ".");
        }
        if (a.getIdUsuario().equals(u.getId())) {
            throw new EntradaInvalidaException("Você responde como " + a.getNome() + ": as conversas chegam para você na lista.");
        }
        return a;
    }

    private LugiaConversaDto conversaDoUsuario(UsuarioAutenticado u, Long idConversa) {
        return repository.buscarConversa(u.getId(), idConversa).orElseThrow(LugiaServiceImpl::naoEncontrada);
    }

    private static NaoEncontradoException naoEncontrada() {
        return new NaoEncontradoException("Conversa não encontrada.");
    }

    /** Um modelo de um provedor, como tentativa do modo Automático. */
    static final class Opcao {
        final LugiaIaProvider provedor;
        final String modelo;

        Opcao(LugiaIaProvider provedor, String modelo) {
            this.provedor = provedor;
            this.modelo = modelo;
        }

        String chave() { return provedor.id() + ":" + modelo; }

        boolean aceitaDadosPessoais() { return provedor.aceitaDadosPessoais(modelo); }

        @Override public boolean equals(Object o) { return o instanceof Opcao o1 && o1.chave().equals(chave()); }
        @Override public int hashCode() { return chave().hashCode(); }
    }

    /** Repassa o progresso do agente e guarda o texto já recebido (para gravar se a sessão falhar no meio). */
    private static final class SaidaQueAcumula implements LugiaSaida {
        private final LugiaSaida destino;
        private final StringBuilder recebido;

        SaidaQueAcumula(LugiaSaida destino, StringBuilder recebido) {
            this.destino = destino;
            this.recebido = recebido;
        }

        @Override public void abrir() { destino.abrir(); }
        @Override public void conversa(Long idConversa) { destino.conversa(idConversa); }
        @Override public void texto(String delta) { recebido.append(delta); destino.texto(delta); }
        @Override public void ferramenta(String descricao) { destino.ferramenta(descricao); }
        @Override public void fim(String motivo) { destino.fim(motivo); }
        @Override public void erro(String mensagem) { destino.erro(mensagem); }
    }
}
