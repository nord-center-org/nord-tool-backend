package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.AvatarDto;
import br.com.nord_tool_backend.dto.GameSalaDto;
import br.com.nord_tool_backend.dto.GameSalaContratoDto;
import br.com.nord_tool_backend.dto.GameSalaPrivacidadeDto;
import br.com.nord_tool_backend.dto.GameSalaSnesResumoDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.repository.AvatarRepository;
import br.com.nord_tool_backend.repository.GameBibliotecaRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.GameSalaService;
import br.com.nord_tool_backend.websocket.CanalSala;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Salas do multiplayer dos Games: a tela grande hospeda (vaga 0) e roda o jogo; até 7 celulares entram pelo código
 * e viram controles. O servidor só repassa mensagens: entradas dos celulares para quem hospeda e avisos de quem
 * hospeda para os celulares. As salas vivem em memória (somem num reinício), e cada conexão abre com um bilhete de
 * uso único emitido para quem está logado, porque o navegador não manda o token no WebSocket.
 */
@Slf4j
@Service
public class GameSalaServiceImpl implements GameSalaService {

    static final int MAX_VAGAS = 8;
    /** Etapa 47 do NordGames: quem pede para assistir fica nas vagas de 8 a 19 e entra na rodada seguinte. */
    static final int MAX_ESPECTADORES = 12;
    static final int MAX_SALAS = 500;
    static final int MAX_CHECKPOINTS_WILDDRAW = 12;
    static final int MAX_SALAS_COM_ESTADO = 32;
    /** Tamanho máximo de uma mensagem de celular (entrada e sinal da conexão direta). */
    static final int MAX_MENSAGEM = 8 * 1024;
    /** A tela manda os quadros do jogo para quem não tem conexão direta: mensagens maiores e mais frequentes. */
    static final int MAX_MENSAGEM_TELA = 48 * 1024;
    static final int MAX_POR_SEGUNDO = 90;
    static final int MAX_POR_SEGUNDO_TELA = 400;
    static final Duration VALIDADE_BILHETE = Duration.ofSeconds(60);
    static final Duration SALA_OCIOSA = Duration.ofMinutes(5);
    private static final Duration SALA_SNES_OCIOSA = Duration.ofMinutes(5);
    static final Duration SALA_MAXIMA = Duration.ofHours(6);
    static final String ALFABETO = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    static final int TAMANHO_CODIGO = 4;
    private static final Pattern MODO = Pattern.compile("^[a-z0-9_-]{1,40}$");
    private static final Pattern JOGO = Pattern.compile("^[a-z0-9-]{1,40}$");
    private static final String PREFIXO_SNES = "sn-";
    private static final int MAX_ESPECTADORES_SNES = 12;
    private static final int VAGAS_SNES = GameSalaSnesProtocolo.VAGAS;
    private static final int MAX_MENSAGEM_SNES = 1024;
    private static final Pattern CODIGO = Pattern.compile("^[A-Z0-9]{4}$");
    private static final Pattern DISPOSITIVO_SNES = Pattern.compile("^[0-9a-f]{32}$");
    private static final String TIPO = "t";
    private static final String DADOS = "d";
    private static final String VAGA = "vaga";
    private static final Set<String> JOGOS_PRIVADOS = Set.of("cartas", "truco", "naval", "domino", "tycoon", "limiar");
    private static final Set<String> ESPELHO_PUBLICO = Set.of("bombas", "kart");
    private static final Set<String> CAMPOS_PRIVADOS_ESPELHO = Set.of("semente", "escondidos", "mao", "cartas", "frota", "frotas", "checkpoint", "idUsuario", "idRemoto", "destinoUsuario", "bilhete", "token");
    private static final Set<String> FASES_PUBLICAS = Set.of("lobby", "contagem", "jogando", "fimRodada", "fimPartida");

    private static final class Vaga {
        private final Long idUsuario;
        private final String nome;
        private final String avatar;
        private final String dispositivo;
        private CanalSala canal;
        private Instant reservaAte;
        private String jogoAssistido;
        private long conexaoEspectador;
        private boolean saiuPartidaWilddraw, admitidaWilddraw;
        private Instant reservaWilddrawAte, novaTentativaWilddraw;
        private long janela;
        private int mensagens;
        /** Ordem de chegada na sala; a fila dos espectadores segue por ela, não pelo número da vaga, que é reaproveitado. */
        private long ordem;
        private int ultimaEntradaWilddraw = -1;

        private Vaga(Long idUsuario, String nome, String avatar, String dispositivo) {
            this.idUsuario = idUsuario;
            this.nome = nome;
            this.avatar = avatar;
            this.dispositivo = dispositivo;
        }
    }

    private static final class Sala {
        private final String codigo;
        private final UUID instanciaWilddraw = UUID.randomUUID();
        private final String jogo;
        private final Instant criadaEm;
        private final Map<Integer, Vaga> vagas = new TreeMap<>();
        private final Set<Integer> vagasNativasLiberadas = new java.util.HashSet<>();
        private Instant ultimaAtividade;
        private Instant anfitriaoAusenteDesde;
        private boolean emPartidaNativa;
        private String modoNativo;
        private long proximaOrdem;
        private final GameSalaConvites convites = new GameSalaConvites();
        private final GameSalaCheckpointWilddraw checkpointWilddraw = new GameSalaCheckpointWilddraw();
        private final GameSalaSnesProtocolo snes;

        private Sala(String codigo, String jogo, Instant agora, GameSalaSnesProtocolo snes) {
            this.codigo = codigo;
            this.jogo = jogo;
            this.criadaEm = agora;
            this.snes = snes;
            this.ultimaAtividade = agora;
            this.anfitriaoAusenteDesde = snes == null ? agora : null;
        }

        private boolean permitePrivacidade() { return snes == null && "limiar".equals(jogo); }

        private int vagaAnfitriao() { return snes == null ? 0 : snes.lider(); }

        private Vaga anfitriao() { return vagas.get(vagaAnfitriao()); }

        private Vaga chegou(Vaga vaga) {
            vaga.ordem = proximaOrdem++;
            return vaga;
        }
    }

    /** O bilhete vale para a pessoa que o recebeu: se a vaga for reaproveitada por outra pessoa, ele deixa de valer. */
    private static final class Bilhete {
        private final String codigo;
        private final int vaga;
        private final Vaga dono;
        private final Instant expiraEm;

        private Bilhete(String codigo, int vaga, Vaga dono, Instant expiraEm) {
            this.codigo = codigo;
            this.vaga = vaga;
            this.dono = dono;
            this.expiraEm = expiraEm;
        }
    }

    private static final class Ligacao {
        private final String codigo;
        private final int vaga;

        private Ligacao(String codigo, int vaga) {
            this.codigo = codigo;
            this.vaga = vaga;
        }
    }

    private final Map<String, Sala> salas = new HashMap<>();
    private final GameSalaAvisosWilddraw avisosWilddraw = new GameSalaAvisosWilddraw();
    private WilddrawSalaReserva reservaWilddraw;
    private final Map<String, Bilhete> bilhetes = new HashMap<>();
    private final Map<String, Ligacao> ligacoes = new HashMap<>();
    private final AutorizacaoService autorizacao;
    private final AvatarRepository avatares;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final SecureRandom aleatorio;
    private final GameBibliotecaRepository biblioteca;
    private final boolean snesOnline;
    private final GamesBanimentoVerificador banimentos;

    @Autowired
    public GameSalaServiceImpl(AutorizacaoService autorizacao, AvatarRepository avatares, ObjectMapper mapper, Clock clock,
                               GameBibliotecaRepository biblioteca, @Value("${nord-tool.games.snes-online:true}") boolean snesOnline,
                               GamesBanimentoVerificador banimentos) {
        this(autorizacao, avatares, mapper, clock, new SecureRandom(), biblioteca, snesOnline, banimentos);
    }

    GameSalaServiceImpl(AutorizacaoService autorizacao, AvatarRepository avatares, ObjectMapper mapper, Clock clock,
                        SecureRandom aleatorio, GameBibliotecaRepository biblioteca, boolean snesOnline,
                        GamesBanimentoVerificador banimentos) {
        this.autorizacao = autorizacao;
        this.avatares = avatares;
        this.mapper = mapper;
        this.clock = clock;
        this.aleatorio = aleatorio;
        this.biblioteca = biblioteca;
        this.snesOnline = snesOnline;
        this.banimentos = banimentos;
    }

    @Autowired(required = false)
    void definirReservaWilddraw(WilddrawSalaReserva reserva) {
        this.reservaWilddraw = reserva;
    }
    private GameSalaSnesProtocolo jogoSnes(String jogo, EstadoInicialSnes estado) {
        if (!jogo.startsWith(PREFIXO_SNES)) return null;
        if (!snesOnline) throw new EntradaInvalidaException("Partidas online de SNES estão indisponíveis.");
        String texto = jogo.substring(PREFIXO_SNES.length());
        UUID id;
        try { id = UUID.fromString(texto); }
        catch (IllegalArgumentException e) { throw new EntradaInvalidaException("Cartucho inválido.", e); }
        if (!id.toString().equals(texto)) throw new EntradaInvalidaException("Cartucho inválido.");
        String hash = biblioteca.hashDoCartucho(id)
                .orElseThrow(() -> new NaoEncontradoException("Cartucho não publicado no catálogo."));
        if (estado != null && !estado.rom.equals(hash)) throw new EntradaInvalidaException("O save pertence a outro cartucho.");
        return new GameSalaSnesProtocolo(hash, estado);
    }

    @Override
    public synchronized GameSalaDto criar(String jogo, String dispositivo) {
        Long eu = exigirParaEntrar(jogo != null && jogo.startsWith(PREFIXO_SNES));
        return criarInterno(jogo, dispositivo, eu, null);
    }

    @Override
    public synchronized GameSalaDto criarSnesDeEstado(String jogo, String dispositivo, String rom, String motor, byte[] estado) {
        Long eu = exigirParaEntrar(true);
        if (jogo == null || !jogo.startsWith(PREFIXO_SNES)) throw new EntradaInvalidaException("O estado inicial só se aplica a salas SNES.");
        if (dispositivoSnes(dispositivo) == null) throw new EntradaInvalidaException("Identifique o aparelho para abrir uma sala a partir de um save.");
        return criarInterno(jogo, dispositivo, eu, new EstadoInicialSnes(rom, motor, estado));
    }

    /** SPEC-37 E04: o que é emulação (salas de SNES) exige também o subacesso de emulação, inclusive por código ou link. */
    private UsuarioAutenticado exigir(boolean emulacao) {
        return autorizacao.exigir(emulacao ? Modulo.GAMES_EMULACAO : Modulo.GAMES, Acao.LEITURA);
    }

    /** SPEC-37 E04: abrir ou entrar numa sala (por código ou link) também recusa quem tem banimento vigente. */
    private Long exigirParaEntrar(boolean emulacao) {
        Long eu = exigir(emulacao).getId();
        banimentos.exigirSemBanimento(eu);
        return eu;
    }

    private GameSalaDto criarInterno(String jogo, String dispositivo, Long eu, EstadoInicialSnes estado) {
        if (jogo == null || !JOGO.matcher(jogo).matches()) throw new EntradaInvalidaException("Jogo inválido");
        removerExpirados(clock.instant());
        if ("limiar".equals(jogo)) {
            Sala ativa = salaWilddrawDaConta(eu);
            if (ativa != null) {
                if (ativa.anfitriao() != null && eu.equals(ativa.anfitriao().idUsuario)) {
                    return ingresso(ativa, ativa.vagaAnfitriao());
                }
                throw conflitoWilddrawAtiva();
            }
        }
        String chave = jogo.startsWith(PREFIXO_SNES) ? dispositivoSnes(dispositivo) : null;
        if (jogo.startsWith(PREFIXO_SNES)) {
            for (Sala existente : salas.values()) {
                if (existente.snes != null && eu.equals(existente.anfitriao().idUsuario)) {
                    if (existente.jogo.equals(jogo)) {
                        if (mesmoDispositivo(existente.anfitriao(), eu, chave)) {
                            EstadoInicialSnes atual = existente.snes.estadoInicial();
                            if (estado == null || (atual != null && atual.digest.equals(estado.digest)
                                    && atual.motor.equals(estado.motor) && !existente.snes.emPartida())) {
                                return ingresso(existente, existente.vagaAnfitriao());
                            }
                            throw new ConflitoException("Encerre sua sala atual para abrir outra a partir de um save.");
                        }
                        throw new ConflitoException("Esta conta já hospeda uma sala. Neste aparelho, entre pela lista de salas disponíveis.");
                    }
                    throw new ConflitoException("Encerre sua outra sala de SNES antes de abrir uma nova.");
                }
            }
        }
        GameSalaSnesProtocolo snes = jogoSnes(jogo, estado);
        if (estado != null && salas.values().stream().filter(s -> s.snes != null && s.snes.estadoInicial() != null)
                .count() >= MAX_SALAS_COM_ESTADO) {
            throw new ConflitoException("Muitas salas com save inicial em uso. Tente de novo em instantes.");
        }
        if (!"limiar".equals(jogo)) {
            // Caminho anterior de todos os outros jogos, inclusive SNES.
            new ArrayList<>(salas.values()).stream()
                    .filter(s -> s.snes == null && s.anfitriao() != null && eu.equals(s.anfitriao().idUsuario))
                    .forEach(s -> fecharSala(s, "Quem hospeda abriu outra sala"));
            if (salas.size() >= MAX_SALAS) throw new ConflitoException("Muitas salas abertas agora. Tente de novo em instantes.");
            Sala outra = new Sala(novoCodigo(), jogo, clock.instant(), snes);
            outra.vagas.put(0, outra.chegou(pessoa(eu, chave)));
            salas.put(outra.codigo, outra);
            return ingresso(outra, 0);
        }
        Sala sala = new Sala(novoCodigo(), jogo, clock.instant(), snes);
        Vaga primeira = pessoa(eu, chave);
        // Uma reserva recusada nao fecha outra sala do jogador.
        reservarWilddraw(sala, primeira, clock.instant(), true);
        try {
            // Uma sala hospedada por pessoa: abrir outra fecha a anterior.
            new ArrayList<>(salas.values()).stream()
                    .filter(s -> s.snes == null && s.anfitriao() != null && eu.equals(s.anfitriao().idUsuario))
                    .forEach(s -> fecharSala(s, "Quem hospeda abriu outra sala"));
            if (salas.size() >= MAX_SALAS) throw new ConflitoException("Muitas salas abertas agora. Tente de novo em instantes.");
            sala.vagas.put(0, sala.chegou(primeira));
            salas.put(sala.codigo, sala);
            return ingresso(sala, 0);
        } catch (RuntimeException erro) {
            salas.remove(sala.codigo);
            liberarReservaWilddraw(sala, primeira);
            throw erro;
        }
    }

    @Override
    public synchronized GameSalaDto entrar(String codigo) {
        return entrarPorTipo(codigo, false, null, null, false);
    }

    @Override
    public synchronized GameSalaDto entrar(String codigo, String convite) {
        return entrarPorTipo(codigo, false, null, convite, false);
    }

    @Override
    public synchronized GameSalaDto entrar(String codigo, boolean assistir) {
        return entrarPorTipo(codigo, false, null, null, assistir);
    }

    @Override
    public synchronized GameSalaDto entrar(String codigo, String convite, boolean assistir) {
        return entrarPorTipo(codigo, false, null, convite, assistir);
    }

    private Sala salaDoAnfitriao(String codigo) {
        return salaDoAnfitriao(codigo, false);
    }

    private Sala salaDoAnfitriao(String codigo, boolean somenteLeitura) {
        Long eu = autorizacao.exigir(Modulo.GAMES, Acao.LEITURA).getId();
        Sala sala = sala(codigo, somenteLeitura);
        if (sala.anfitriao() == null || !eu.equals(sala.anfitriao().idUsuario)) {
            throw new NaoEncontradoException("Sala não encontrada.");
        }
        return sala;
    }

    @Override
    public synchronized GameSalaPrivacidadeDto privacidade(String codigo) {
        Sala sala = salaDoAnfitriao(codigo, true);
        return sala.permitePrivacidade() ? sala.convites.visao(clock.instant())
                : new GameSalaPrivacidadeDto(false, false, null, null);
    }

    @Override
    public synchronized GameSalaPrivacidadeDto alterarPrivacidade(String codigo, boolean privada) {
        Sala sala = salaDoAnfitriao(codigo);
        if (!sala.permitePrivacidade()) throw new NaoEncontradoException("Privacidade não disponível neste jogo.");
        return sala.convites.alterar(privada, clock.instant(), aleatorio);
    }

    @Override
    public synchronized GameSalaPrivacidadeDto renovarConvite(String codigo) {
        Sala sala = salaDoAnfitriao(codigo);
        if (!sala.permitePrivacidade()) throw new NaoEncontradoException("Convites não disponíveis neste jogo.");
        return sala.convites.renovar(clock.instant(), aleatorio);
    }

    @Override
    public synchronized ObjectNode consultarAvisosWilddraw() {
        Long eu = autorizacao.exigir(Modulo.GAMES, Acao.LEITURA).getId();
        Instant agora = clock.instant();
        return visaoAvisos(avisosWilddraw.consultar(eu, agora), agora);
    }

    @Override
    public synchronized ObjectNode preferenciaAvisosWilddraw(boolean habilitado) {
        Long eu = autorizacao.exigir(Modulo.GAMES, Acao.LEITURA).getId();
        Instant agora = clock.instant();
        removerExpirados(agora);
        return visaoAvisos(avisosWilddraw.preferencia(eu, habilitado, agora, aleatorio), agora);
    }

    private boolean avisoValido(GameSalaAvisosWilddraw.Aviso aviso, Instant agora) {
        Sala atual = salas.get(aviso.sala);
        return atual != null && atual == aviso.instancia && !salaExpirada(atual, agora) && !aviso.encerrado
                && agora.isBefore(aviso.vence) && atual.convites.permite(aviso.token, agora);
    }

    private ObjectNode visaoAvisos(GameSalaAvisosWilddraw.Preferencia p, Instant agora) {
        ObjectNode no = mapper.createObjectNode().put("habilitado", p != null);
        if (p != null) no.put("codigoReceber", p.codigo).put("expiraEm", p.vence.toString());
        else no.putNull("codigoReceber").putNull("expiraEm");
        var lista = no.putArray("avisos");
        if (p != null) for (GameSalaAvisosWilddraw.Aviso a : p.avisos) {
            if (avisoValido(a, agora)) lista.addObject().put("id", a.id).put("anfitriao", a.anfitriao)
                    .put("expiraEm", a.vence.toString());
        }
        return no;
    }

    @Override
    public synchronized ObjectNode convidarAvisoWilddraw(String codigo, String destino) {
        Sala sala = salaDoAnfitriao(codigo);
        if (!sala.permitePrivacidade() || sala.anfitriao().canal == null) throw new NaoEncontradoException("Sala não encontrada.");
        Instant agora = clock.instant();
        String token = null;
        Instant vence = agora.plus(GameSalaConvites.VALIDADE);
        if (sala.convites.privada()) {
            GameSalaPrivacidadeDto visao = sala.convites.visao(agora);
            token = visao.getConvite();
            if (token == null) throw new ConflitoException("Renove o convite privado antes de enviar.");
            vence = Instant.parse(visao.getExpiraEm());
        }
        avisosWilddraw.convidar(sala.anfitriao().idUsuario, destino, sala.codigo, nomePublico(sala.anfitriao()),
                token, sala, vence, agora, aleatorio);
        return mapper.createObjectNode().put("enviado", true);
    }

    @Override
    public synchronized ObjectNode aceitarAvisoWilddraw(String id) {
        Long eu = autorizacao.exigir(Modulo.GAMES, Acao.LEITURA).getId();
        Instant agora = clock.instant();
        removerExpirados(agora);
        GameSalaAvisosWilddraw.Aviso a = avisosWilddraw.encontrar(eu, id, agora);
        if (a == null || !avisoValido(a, agora)) throw new NaoEncontradoException("Convite indisponível ou vencido.");
        // A adesão normal ainda valida permissão, capacidade e reserva da vaga.
        ObjectNode ingresso = mapper.createObjectNode().put("codigo", a.sala);
        if (salas.get(a.sala).convites.privada()) ingresso.put("convite", a.token); else ingresso.putNull("convite");
        // O HTTP pode ser repetido; apenas a admissao WebSocket consome o aviso.
        return ingresso;
    }

    @Override
    public synchronized ObjectNode dispensarAvisoWilddraw(String id) {
        Long eu = autorizacao.exigir(Modulo.GAMES, Acao.LEITURA).getId();
        Instant agora = clock.instant();
        avisosWilddraw.encerrar(avisosWilddraw.encontrar(eu,id,agora));
        return visaoAvisos(avisosWilddraw.consultar(eu,agora),agora);
    }

    @Override
    public synchronized GameSalaDto entrarSnes(String codigo, String dispositivo) {
        return entrarPorTipo(codigo, true, dispositivo, null, false);
    }

    @Override
    public synchronized List<GameSalaSnesResumoDto> salasSnes() {
        exigir(true);
        removerExpirados(clock.instant(), false);
        return salas.values().stream().filter(s -> s.snes != null)
                .sorted(Comparator.comparing((Sala s) -> s.criadaEm).reversed().thenComparing(s -> s.codigo))
                .map(this::resumirSnes).collect(Collectors.toList());
    }

    @Override
    public synchronized List<GameSalaSnesResumoDto> salasNativas() {
        autorizacao.exigir(Modulo.GAMES, Acao.LEITURA);
        Instant agora = clock.instant();
        removerExpirados(agora, false);
        return salas.values().stream().filter(s -> s.snes == null && s.anfitriao().canal != null
                        && !salaExpirada(s, agora) && !s.convites.privada())
                .sorted(Comparator.comparing((Sala s) -> s.criadaEm).reversed().thenComparing(s -> s.codigo))
                .map(s -> {
                    // Só quem ocupa vaga de jogador entra na lista de nomes; o espectador é só contado.
                    List<String> nomes = new ArrayList<>();
                    int espectadores = 0;
                    for (Map.Entry<Integer, Vaga> entrada : s.vagas.entrySet()) {
                        if (entrada.getValue().canal == null) continue;
                        if (entrada.getKey() < MAX_VAGAS) nomes.add(nomePublico(entrada.getValue()));
                        else espectadores++;
                    }
                    return new GameSalaSnesResumoDto(s.codigo, s.jogo, s.permitePrivacidade() ? vagasWilddrawVisiveis(s, agora) : nomes.size(), espectadores, true,
                            s.emPartidaNativa, nomePublico(s.anfitriao()), MAX_VAGAS, nomes, true, s.modoNativo, contrato(s));
                }).collect(Collectors.toList());
    }

    private GameSalaSnesResumoDto resumirSnes(Sala sala) {
        List<String> nomes = new ArrayList<>();
        int espectadores = 0;
        for (Map.Entry<Integer, Vaga> entrada : sala.vagas.entrySet()) {
            if (entrada.getValue().canal == null) continue;
            if (entrada.getKey() < VAGAS_SNES) nomes.add(nomePublico(entrada.getValue()));
            else espectadores++;
        }
        return new GameSalaSnesResumoDto(sala.codigo, sala.jogo, nomes.size(), espectadores,
                sala.anfitriao().canal != null, sala.snes.emPartida(), nomePublico(sala.anfitriao()),
                VAGAS_SNES, nomes, sala.snes.replayDisponivel(), null, contrato(sala));
    }

    private static String nomePublico(Vaga pessoa) {
        String nome = pessoa.nome.strip();
        if (nome.isEmpty() || nome.contains("@")) return "Jogador";
        return nome.substring(0, Math.min(nome.length(), 80));
    }

    @Override
    public synchronized ObjectNode quadrosSnes(String codigo, int desde, String dispositivo) {
        Long eu = exigir(true).getId();
        if (desde < 0) throw new EntradaInvalidaException("Quadro inválido.");
        Sala sala = sala(codigo, true);
        if (sala.snes == null) throw new NaoEncontradoException("Sala de SNES não encontrada.");
        String chave = dispositivoSnes(dispositivo);
        boolean participante = sala.vagas.values().stream().anyMatch(v -> v.canal != null && mesmoDispositivo(v, eu, chave));
        if (!participante) throw new AcessoNegadoException("Conecte-se a esta sala para receber os quadros.");
        return sala.snes.replay(desde, mapper);
    }

    @Override
    public synchronized ObjectNode estadoInicialSnes(String codigo, String dispositivo) {
        Long eu = exigir(true).getId();
        Sala sala = sala(codigo, true);
        if (sala.snes == null) throw new NaoEncontradoException("Sala de SNES não encontrada.");
        String chave = dispositivoSnes(dispositivo);
        boolean participante = chave != null && sala.vagas.values().stream()
                .anyMatch(v -> v.canal != null && mesmoDispositivo(v, eu, chave));
        if (!participante) throw new AcessoNegadoException("Conecte este aparelho à sala para receber o save inicial.");
        EstadoInicialSnes estado = sala.snes.estadoInicial();
        ObjectNode resposta = mapper.createObjectNode();
        if (estado != null) resposta.put("estado", estado.base64()).put("shaEstado", estado.digest)
                .put("motor", estado.motor).put("sha256", estado.rom);
        return resposta;
    }

    @Override
    public synchronized void fecharSnes(String codigo, String dispositivo) {
        Long eu = exigir(true).getId();
        Sala sala = sala(codigo);
        if (sala.snes == null) throw new NaoEncontradoException("Sala de SNES não encontrada.");
        if (!mesmoDispositivo(sala.anfitriao(), eu, dispositivoSnes(dispositivo))) throw new AcessoNegadoException("Só quem hospeda pode encerrar a sala.");
        fecharSala(sala, "Quem hospeda encerrou a partida de SNES.");
    }

    private GameSalaDto entrarPorTipo(String codigo, boolean ehSnes, String dispositivo, String convite, boolean assistir) {
        Long eu = exigirParaEntrar(ehSnes);
        Sala sala = sala(codigo);
        boolean salaSnes = sala.snes != null;
        if (salaSnes != ehSnes) throw new NaoEncontradoException("Sala não encontrada para esse modo.");
        if (sala.permitePrivacidade()) {
            Sala ativa = salaWilddrawDaConta(eu);
            if (ativa != null && ativa != sala) throw conflitoWilddrawAtiva();
        }
        String chave = ehSnes ? dispositivoSnes(dispositivo) : null;
        if (ehSnes && sala.snes.estadoInicial() != null && chave == null) {
            throw new EntradaInvalidaException("Identifique este aparelho para entrar numa sala iniciada de um save.");
        }
        Integer minha = sala.vagas.entrySet().stream().filter(e -> mesmoDispositivo(e.getValue(), eu, chave))
                .map(Map.Entry::getKey).findFirst().orElse(null);
        if (!ehSnes && minha != null && reservaNativaVencida(sala, minha, clock.instant())) {
            throw new ConflitoException("O prazo de retorno desta vaga terminou. Aguarde a próxima rodada.");
        }
        if (ehSnes && minha != null && minha != sala.vagaAnfitriao() && minha < VAGAS_SNES
                && sala.snes.emPartida() && (chave == null || !sala.snes.replayDisponivel())) {
            throw new ConflitoException("Você já está jogando nesta sala em outro aparelho.");
        }
        if (minha == null) {
            if (!sala.convites.permite(convite, clock.instant())) {
                throw new NaoEncontradoException("Sala não encontrada. Confira o convite com quem hospeda.");
            }
            int limite = sala.snes == null ? MAX_VAGAS : VAGAS_SNES + MAX_ESPECTADORES_SNES;
            if (ehSnes && sala.snes.emPartida() && !sala.snes.replayDisponivel()) {
                throw new ConflitoException("O limite de sincronização desta partida foi atingido.");
            }
            int primeira = ehSnes ? 0 : 1;
            // Quem pede para assistir com a partida em andamento espera a rodada seguinte, mesmo com vaga livre.
            boolean soAssistir = !ehSnes && assistir && sala.emPartidaNativa;
            for (int v = primeira; v < limite && minha == null && !soAssistir; v++) {
                if (!sala.vagas.containsKey(v)) minha = v;
            }
            for (int v = MAX_VAGAS; !ehSnes && assistir && v < MAX_VAGAS + MAX_ESPECTADORES && minha == null; v++) {
                if (!sala.vagas.containsKey(v)) minha = v;
            }
            if (minha == null && soAssistir) throw new ConflitoException("A sala atingiu o limite de espectadores.");
            if (minha == null) throw new ConflitoException(sala.snes == null
                    ? "Sala cheia: já tem " + limite + " jogadores" : "A sala atingiu o limite de espectadores.");
            Vaga nova = pessoa(eu, chave);
            reservarWilddraw(sala, nova, clock.instant(), true);
            sala.vagas.put(minha, sala.chegou(nova));
            if (!ehSnes) sala.ultimaAtividade = clock.instant();
            enviarJogadores(sala);
        }
        return ingresso(sala, minha);
    }

    @Override
    public synchronized void conectar(String bilhete, CanalSala canal) {
        Bilhete b = bilhete == null ? null : bilhetes.remove(bilhete);
        Sala sala = b == null ? null : salas.get(b.codigo);
        if (sala != null && expirouSemAnfitriao(sala, clock.instant())) {
            fecharSala(sala, "Sala encerrada por ausência do anfitrião");
            canal.fechar("Sala encerrada por ausência do anfitrião");return;
        }
        Vaga vaga = sala == null ? null : sala.vagas.get(b.vaga);
        if (vaga == null || vaga != b.dono || !clock.instant().isBefore(b.expiraEm) || sala.snes != null && expirouVazia(sala, clock.instant())) {
            canal.fechar("Bilhete inválido ou vencido");
            return;
        }
        if (reservaNativaVencida(sala, b.vaga, clock.instant())) {
            canal.fechar("O prazo de retorno desta vaga terminou");return;
        }
        // SPEC-37 E04: o banimento que passou a valer depois do ingresso também barra a admissão (sem tirar o canal ativo).
        String bloqueio = banimentos.bloqueio(vaga.idUsuario).orElse(null);
        if (bloqueio != null) {
            canal.fechar(bloqueio);
            return;
        }
        if (sala.permitePrivacidade() && b.vaga == sala.vagaAnfitriao()
                && sala.emPartidaNativa && vaga.canal != null && !sala.checkpointWilddraw.tem()) {
            canal.fechar("Aguardando checkpoint Wilddraw do anfitrião");
            return;
        }
        try { reservarWilddraw(sala, vaga, clock.instant(), false); }
        catch (RuntimeException erro) { canal.fechar("Reserva Wilddraw indisponível"); return; }
        if (vaga.canal != null) {
            CanalSala anterior = vaga.canal;
            ligacoes.remove(anterior.id());
            vaga.canal = null;
            anterior.fechar("Conectado em outro aparelho");
            if (sala.snes != null && b.vaga == sala.vagaAnfitriao()) pausarSnes(sala);
            else if (sala.snes != null && b.vaga < VAGAS_SNES) {
                sala.snes.soltar(b.vaga);
                if (sala.snes.emPartida()) enviarSnes(sala, sala.vagaAnfitriao(),
                        mapper.createObjectNode().put(TIPO, "snes-soltar").put(VAGA, b.vaga));
            }
        }
        vaga.canal = canal;
        if (sala.snes == null && b.vaga >= MAX_VAGAS) { vaga.conexaoEspectador++; vaga.jogoAssistido = null; }
        if (sala.snes == null && b.vaga == 0) sala.anfitriaoAusenteDesde = null;
        banimentos.registrarParticipacao("SALA_JOGO", sala.codigo, sala, vaga.idUsuario);
        vaga.ultimaEntradaWilddraw = -1;
        vaga.reservaAte = null;
        vaga.saiuPartidaWilddraw = false;
        ligacoes.put(canal.id(), new Ligacao(sala.codigo, b.vaga));
        sala.ultimaAtividade = clock.instant();
        ObjectNode boasVindas = mapper.createObjectNode().put(TIPO, "sala").put("codigo", sala.codigo).put("jogo", sala.jogo)
                .put(VAGA, b.vaga).put("anfitriao", b.vaga == sala.vagaAnfitriao())
                .put("espectador", sala.snes != null ? b.vaga >= VAGAS_SNES : b.vaga >= MAX_VAGAS);
        if (sala.snes == null) boasVindas.put("emPartida", sala.emPartidaNativa);
        else sala.snes.informarEstado(boasVindas.put("snesEco", true).put("snesInicioDireto", true).put("snesRelogio", true));
        boasVindas.set("contrato", mapper.valueToTree(contrato(sala)));
        boasVindas.set("jogadores", jogadores(sala));
        if (sala.permitePrivacidade() && b.vaga == sala.vagaAnfitriao()) {
            sala.checkpointWilddraw.interromper();
            boasVindas.put("wdRetomadaDisponivel", sala.checkpointWilddraw.tem());
        }
        canal.enviar(boasVindas.toString());
        if (sala.permitePrivacidade()) {
            vaga.admitidaWilddraw = true;
            avisosWilddraw.encerrarNaSala(vaga.idUsuario, sala, clock.instant());
        }
        if (sala.permitePrivacidade() && b.vaga == sala.vagaAnfitriao() && sala.emPartidaNativa) {
            for (ObjectNode parte : sala.checkpointWilddraw.enviar(mapper)) canal.enviar(parte.toString());
        }
        if (sala.snes != null && b.vaga != sala.vagaAnfitriao() && sala.snes.emPartida()) {
            canal.enviar(sala.snes.inicio(mapper).put("replay", true).toString());
        }
        if (sala.snes != null && sala.anfitriao().canal == null && b.vaga < VAGAS_SNES) promoverSnes(sala);
        enviarJogadores(sala);
    }

    @Override
    public synchronized void receber(CanalSala canal, String mensagem) {
        Ligacao l = ligacoes.get(canal.id());
        Sala sala = l == null ? null : salas.get(l.codigo);
        Vaga vaga = sala == null ? null : sala.vagas.get(l.vaga);
        if (vaga == null || vaga.canal != canal || mensagem == null) return;
        if (expirouSemAnfitriao(sala, clock.instant())) { fecharSala(sala, "Sala encerrada por ausência do anfitrião"); return; }
        if (!renovarReservaWilddraw(sala, l.vaga, vaga, clock.instant())) return;
        boolean daTela = l.vaga == 0;
        int tamanhoMaximo = sala.snes == null ? (daTela ? MAX_MENSAGEM_TELA : MAX_MENSAGEM) : MAX_MENSAGEM_SNES;
        if (mensagem.length() > tamanhoMaximo) {
            canal.enviar(erro("Mensagem grande demais"));
            return;
        }
        if (!dentroDoLimite(vaga, sala.snes == null && daTela ? MAX_POR_SEGUNDO_TELA : MAX_POR_SEGUNDO)) return;
        JsonNode no;
        try {
            no = mapper.readTree(mensagem);
        } catch (JacksonException e) {
            canal.enviar(erro("Mensagem inválida"));
            return;
        }
        if (no == null || !no.isObject()) {
            canal.enviar(erro("Mensagem inválida"));
            return;
        }
        sala.ultimaAtividade = clock.instant();
        String tipo = no.path(TIPO).asString("");
        if ("ping".equals(tipo)) {
            ObjectNode pong = mapper.createObjectNode().put(TIPO, "pong");
            if (sala.permitePrivacidade() && GameSalaEntradaWilddraw.numeroSequencia(no.get("n"))) pong.put("n", no.get("n").intValue());
            canal.enviar(pong.toString());
        } else if (sala.snes != null) {
            doSnes(sala, l.vaga, tipo, no);
        } else if (l.vaga == 0) {
            doAnfitriao(sala, tipo, no);
        } else {
            doControle(sala, l.vaga, tipo, no);
        }
    }

    private void doSnes(Sala sala, int vaga, String tipo, JsonNode no) {
        if ("sair".equals(tipo)) {
            CanalSala canal = sala.vagas.get(vaga).canal;
            desconectar(canal);
            canal.fechar("Saiu da sala");
            return;
        }
        if ("fechar".equals(tipo)) {
            if (vaga == sala.vagaAnfitriao()) fecharSala(sala, "Quem hospeda encerrou a partida de SNES.");
            else enviarErro(sala.vagas.get(vaga), "Só quem hospeda pode encerrar a sala.");
            return;
        }
        if (vaga >= VAGAS_SNES) return;
        if ("snes-pronto".equals(tipo)) {
            if (!sala.snes.pronto(vaga, no)) {
                enviarErro(sala.vagas.get(vaga), "Cartucho ou preparação inválidos.");
                return;
            }
            enviarLobbySnes(sala);
            return;
        }
        if ("snes-presente".equals(tipo)) {
            sala.snes.confirmarSincronia(vaga);
            return;
        }
        if ("snes-comecar".equals(tipo)) {
            if (vaga != sala.vagaAnfitriao() || sala.snes.emPartida()) return;
            int ativos = vagasSnesConectadas(sala);
            boolean direto = no.path("direto").isBoolean() && no.path("direto").booleanValue();
            int prontos = direto ? sala.snes.prontosParaInicioAutomatico(ativos) : ativos;
            if (!sala.snes.podeIniciar(prontos)) {
                // Um convidado pode se conectar entre o último aviso e o clique do anfitrião.
                // Atualiza a sala de espera em vez de enviar um erro que fecha o player.
                enviarLobbySnes(sala);
                return;
            }
            if (!sala.snes.iniciar(prontos)) {
                broadcast(sala, erro("Os jogadores estão com versões incompatíveis."));
                return;
            }
            // A abertura direta pode acontecer enquanto um convidado abre o socket.
            // Nesse modo o bilhete continua válido até o prazo normal da reserva.
            if (!direto) {
                for (int v = 0; v < VAGAS_SNES; v++) {
                    if ((ativos & (1 << v)) == 0) soltarVaga(sala, v);
                }
            }
            enviarLobbySnes(sala);
            ObjectNode inicio = sala.snes.inicio(mapper);
            if (!direto) {
                broadcast(sala, inicio.toString());
            } else {
                for (int v = 0; v < VAGAS_SNES; v++) {
                    if ((ativos & (1 << v)) != 0) {
                        enviarSnes(sala, v, (prontos & (1 << v)) != 0 ? inicio : inicio.deepCopy().put("replay", true));
                    }
                }
            }
            return;
        }
        if ("snes-entrada".equals(tipo)) {
            enviarSnes(sala, sala.vagaAnfitriao(), sala.snes.entrada(vaga, no, mapper));
        } else if ("snes-quadros".equals(tipo) || "snes-pulso".equals(tipo)) {
            if (sala.snes.relogioServidor()) return;
            boolean pulso = "snes-pulso".equals(tipo);
            ObjectNode quadros = pulso ? sala.snes.pulso(vaga, no, mapper) : sala.snes.quadros(vaga, no.path(DADOS), mapper);
            if (quadros == null && vaga == sala.vagaAnfitriao()) {
                enviarErro(sala.anfitriao(), "A sequência da partida ficou inconsistente.");
                pausarSnes(sala);
            } else if (quadros != null) {
                String quadro = quadros.toString();
                sala.vagas.forEach((v, participante) -> {
                    if ((pulso || v != sala.vagaAnfitriao()) && participante.canal != null) participante.canal.enviar(quadro);
                });
            }
        } else {
            enviarErro(sala.vagas.get(vaga), "Mensagem inválida para uma partida SNES.");
        }
    }

    private static void enviarSnes(Sala sala, int destino, ObjectNode no) {
        Vaga v = sala.vagas.get(destino);
        if (no != null && v != null && v.canal != null) v.canal.enviar(no.toString());
    }

    private void doAnfitriao(Sala sala, String tipo, JsonNode no) {
        switch (tipo) {
            case "fase":
                if (!no.path("emPartida").isBoolean()) return;
                sala.emPartidaNativa = no.path("emPartida").booleanValue();
                String modo = no.path("modo").asString("");
                sala.modoNativo = sala.emPartidaNativa && MODO.matcher(modo).matches() ? modo : null;
                // O elenco do Wilddraw permanece vinculado à conta durante uma partida.
                // Só libera quem pediu para sair quando o host volta ao lobby.
                if (sala.permitePrivacidade() && !sala.emPartidaNativa) {
                    sala.checkpointWilddraw.limpar();
                    List<Integer> livres = sala.vagas.entrySet().stream()
                            .filter(e -> e.getKey() != 0 && e.getValue().saiuPartidaWilddraw && e.getValue().canal == null)
                            .map(Map.Entry::getKey).collect(Collectors.toList());
                    livres.forEach(v -> soltarVaga(sala, v));
                    if (!livres.isEmpty()) enviarJogadores(sala);
                }
                if (!sala.emPartidaNativa) {
                    sala.vagas.forEach((indice,v)->{if(indice>=MAX_VAGAS)v.jogoAssistido=null;});
                    boolean liberou = liberarVagasNativasExpiradas(sala, clock.instant());
                    if (promoverEspectadores(sala) || liberou) enviarJogadores(sala);
                }
                break;
            case "wd-checkpoint-inicio":
                if (!sala.permitePrivacidade() || !sala.emPartidaNativa) return;
                Instant agora = clock.instant();
                salas.values().forEach(s -> s.checkpointWilddraw.expirarPendente(agora));
                if (!sala.checkpointWilddraw.ocupa() && salas.values().stream().filter(s -> s.checkpointWilddraw.ocupa()).count() >= MAX_CHECKPOINTS_WILDDRAW) {
                    enviarErro(sala.anfitriao(), "Limite de checkpoints Wilddraw em uso");
                    return;
                }
                sala.checkpointWilddraw.iniciar(no, agora);
                break;
            case "wd-checkpoint-parte":
                if (sala.permitePrivacidade() && sala.emPartidaNativa) sala.checkpointWilddraw.parte(no, clock.instant());
                break;
            case "wd-checkpoint-fim":
                if (sala.permitePrivacidade() && sala.emPartidaNativa && sala.checkpointWilddraw.terminar(no, clock.instant())) {
                    sala.anfitriao().canal.enviar(mapper.createObjectNode().put(TIPO, "wd-checkpoint-ok").put("id", no.path("id").asText()).toString());
                }
                break;
            case "todos":
                JsonNode publico = mensagemPublica(sala, no.path(DADOS));
                if (publico == null) { enviarErro(sala.anfitriao(), "Mensagem privada deve ser enviada por vaga"); return; }
                ObjectNode todos = mapper.createObjectNode().put(TIPO, "host");
                todos.set(DADOS, publico);
                sala.vagas.forEach((v, vaga) -> {
                    if (v != 0 && vaga.canal != null) vaga.canal.enviar(todos.toString());
                });
                break;
            case "para":
                int destino = no.path(VAGA).asInt(-1);
                Vaga alvo = sala.vagas.get(destino);
                if (alvo != null && alvo != sala.anfitriao() && alvo.canal != null) {
                    JsonNode dados = dadosParaVaga(sala, destino, alvo, no);
                    if (dados == null) { enviarErro(sala.anfitriao(), "Destinatário da vaga mudou ou exige identidade"); return; }
                    if (destino >= MAX_VAGAS) {
                        dados = projetarEspectador(sala, alvo, no, dados);
                        if (dados == null) return;
                    }
                    ObjectNode para = mapper.createObjectNode().put(TIPO, "host");
                    para.set(DADOS, dados);
                    alvo.canal.enviar(para.toString());
                }
                break;
            case "fechar":
                fecharSala(sala, "Quem hospeda fechou a sala");
                break;
            default:
                enviarErro(sala.anfitriao(), "Tipo de mensagem desconhecido");
        }
    }

    /** Geração da conexão é ecoada pelo host: frame antigo não é redirecionado após reconexão/promoção. */
    private JsonNode projetarEspectador(Sala sala, Vaga alvo, JsonNode envelope, JsonNode dados) {
        JsonNode ordem=envelope.path("destinoOrdem"), conexao=envelope.path("destinoConexao");
        if (!ordem.isIntegralNumber() || !ordem.canConvertToLong() || ordem.longValue()!=alvo.ordem
                || !conexao.isIntegralNumber() || !conexao.canConvertToLong() || conexao.longValue()!=alvo.conexaoEspectador
                || !ESPELHO_PUBLICO.contains(sala.jogo)) return null;
        String k=dados.path("k").asString("");
        if ("partida".equals(k)) {
            String jogo=dados.path("jogo").asString("");
            JsonNode vagas=dados.path("vagas");
            if(!sala.jogo.equals(jogo)||!dados.path("eu").isIntegralNumber()||dados.path("eu").asInt()!=-1
                    || !vagas.isArray() || vagas.isEmpty() || vagas.size()>MAX_VAGAS) {alvo.jogoAssistido=null;return null;}
            ObjectNode publico=copiarCampos(dados,"k","jogo","modo","cenario","eu","vitoriasParaVencer","numero","soControle");
            ArrayNode elenco=mapper.createArrayNode();
            for(JsonNode v:vagas) {
                if(!v.isObject()){alvo.jogoAssistido=null;return null;}
                elenco.add(copiarCampos(v,"nome","bot","avatar"));
            }
            publico.set("vagas",elenco);
            alvo.jogoAssistido=jogo;return semCamposPrivados(publico,0);
        }
        if(!"quadro".equals(k)||!sala.jogo.equals(alvo.jogoAssistido))return null;
        JsonNode estado=dados.path("s"),meta=dados.path("m"),n=dados.path("n");
        if(!n.isIntegralNumber()||!n.canConvertToLong()||n.longValue()<0||!meta.isObject()
                ||!FASES_PUBLICAS.contains(meta.path("fase").asString(""))||!estado.isObject())return null;
        ObjectNode desenho;
        if("bombas".equals(alvo.jogoAssistido)){
            if(!estado.path("jogadores").isArray()||!estado.path("bombas").isArray())return null;
            desenho=copiarCampos(estado,"campanha","largura","altura","bioma","modo","grade","jogadores","bombas","chamas","itens","moedas","passo","duracao","proximoId","morteSubita","terminado","vencedor","timeVencedor");
        }else{
            if(!"natal-v2".equals(estado.path("versaoKart").asString(""))||!estado.path("karts").isArray())return null;
            desenho=copiarCampos(estado,"modo","pista","karts","caixas","misseis","oleos","bombas","falsas","alvos","chegados","fimEm","meta","passo","terminado","vencedor","versaoKart","extra");
        }
        ObjectNode publico=mapper.createObjectNode().put("k","quadro").put("n",n.longValue());
        publico.set("s",semCamposPrivados(desenho,0));
        // O motor de Bombas exige o Map vazio, nunca as posições/item escondidos.
        if("bombas".equals(alvo.jogoAssistido))((ObjectNode)publico.get("s")).set("escondidos",mapper.createObjectNode().set("__m",mapper.createArrayNode()));
        ((ObjectNode)publico.get("s")).set("eventos",mapper.createArrayNode());
        publico.set("ev",dados.path("ev").isArray()?semCamposPrivados(dados.path("ev"),0):mapper.createArrayNode());
        publico.set("m",semCamposPrivados(copiarCampos(meta,"fase","contagem","pausado","rodada","vitorias","placar","ultimo"),0));
        return publico;
    }

    private ObjectNode copiarCampos(JsonNode origem, String... campos) {
        ObjectNode o=mapper.createObjectNode();for(String campo:campos)if(origem.has(campo))o.set(campo,origem.get(campo));return o;
    }

    /** Defesa adicional contra inclusão acidental de campos privados em objetos de renderização. */
    private JsonNode semCamposPrivados(JsonNode valor,int profundidade) {
        if(profundidade>40)return mapper.nullNode();
        if(valor.isObject()){
            ObjectNode o=mapper.createObjectNode();
            for(Map.Entry<String,JsonNode> campo:valor.properties())if(!CAMPOS_PRIVADOS_ESPELHO.contains(campo.getKey()))
                o.set(campo.getKey(),semCamposPrivados(campo.getValue(),profundidade+1));
            return o;
        }
        if(valor.isArray()){
            ArrayNode a=mapper.createArrayNode();for(JsonNode item:valor)a.add(semCamposPrivados(item,profundidade+1));return a;
        }
        return valor;
    }

    /**
     * Mensagens de uma rodada não podem alcançar a próxima conta por reaproveitamento da vaga.
     * Clientes compatíveis informam a identidade esperada no envelope (nunca no payload).
     * O legado funciona em vagas que não foram liberadas; depois, mensagens privadas falham
     * fechadas enquanto o host não está atualizado. Wilddraw mantém seu próprio protocolo
     * de reserva/checkpoint e não recebe a regra de substituição dos demais jogos.
     */
    private JsonNode dadosParaVaga(Sala sala, int destino, Vaga alvo, JsonNode no) {
        JsonNode esperado = no.get("destinoUsuario");
        JsonNode dados = no.path(DADOS);
        if (esperado != null) {
            if (!esperado.isIntegralNumber() || !esperado.canConvertToLong()
                    || esperado.longValue() != alvo.idUsuario) return null;
            return dados;
        }
        if (!sala.vagasNativasLiberadas.contains(destino) || "limiar".equals(sala.jogo)) return dados;
        String k = dados.path("k").asString("");
        String fase = dados.path("fase").asString("");
        if (("fase".equals(k) || k.isEmpty()) && FASES_PUBLICAS.contains(fase))
            return mapper.createObjectNode().put("k", "fase").put("fase", fase);
        if (JOGOS_PRIVADOS.contains(sala.jogo) || Set.of("mao", "partida", "quadro", "fim", "rtc", "lugar").contains(k)) return null;
        return dados;
    }

    /** A difusão nunca leva quadro, partida ou mão privada. Nos jogos privados, só fase pública é permitida. */
    private JsonNode mensagemPublica(Sala sala, JsonNode dados) {
        String k = dados.path("k").asString("");
        if (Set.of("quadro", "mao", "partida").contains(k)) return null;
        if (!JOGOS_PRIVADOS.contains(sala.jogo)) return dados;
        String fase = dados.path("fase").asString("");
        if ((!k.isEmpty() && !"fase".equals(k)) || !FASES_PUBLICAS.contains(fase)) return null;
        // Reconstrói só os dois campos públicos; nunca repassa extras com cartas ou frotas.
        return mapper.createObjectNode().put("k", "fase").put("fase", fase);
    }

    private void doControle(Sala sala, int vaga, String tipo, JsonNode no) {
        if (vaga >= MAX_VAGAS && ("entrada".equals(tipo) || "sinal".equals(tipo))) return;
        if ("entrada".equals(tipo) || "sinal".equals(tipo)) {
            // "sinal": a negociação da conexão direta (celular ↔ tela) também passa só para a tela.
            Vaga anfitriao = sala.anfitriao();
            if (anfitriao != null && anfitriao.canal != null) {
                ObjectNode entrada = mapper.createObjectNode().put(TIPO, tipo).put(VAGA, vaga);
                JsonNode dados = no.path(DADOS);
                if (sala.permitePrivacidade() && "entrada".equals(tipo)) {
                    dados = GameSalaEntradaWilddraw.normalizar(dados, mapper);
                    if (dados == null) return;
                    Vaga origem = sala.vagas.get(vaga);
                    JsonNode n = no.get("n");
                    if (n != null) {
                        if (!GameSalaEntradaWilddraw.numeroSequencia(n) || n.intValue() <= origem.ultimaEntradaWilddraw) return;
                        origem.ultimaEntradaWilddraw = n.intValue();
                    } else if (origem.ultimaEntradaWilddraw >= 0) return;
                    entrada.put("wd", true);
                }
                entrada.set(DADOS, dados);
                anfitriao.canal.enviar(entrada.toString());
            }
        } else if ("sair".equals(tipo)) {
            Vaga saindo = sala.vagas.get(vaga);
            CanalSala canal = saindo.canal;
            ligacoes.remove(canal.id());
            if (sala.permitePrivacidade() && sala.emPartidaNativa && vaga < MAX_VAGAS) {
                // Uma nova conta nunca herda o avatar, inventário ou progresso desta vaga.
                saindo.canal = null;
                saindo.saiuPartidaWilddraw = true;
                liberarReservaWilddraw(sala, saindo);
                bilhetes.values().removeIf(b -> b.codigo.equals(sala.codigo) && b.vaga == vaga);
            } else if (sala.emPartidaNativa && vaga < MAX_VAGAS) {
                saindo.canal = null;
                saindo.reservaAte = clock.instant();
                bilhetes.values().removeIf(b -> b.codigo.equals(sala.codigo) && b.vaga == vaga);
            } else {
                soltarVaga(sala, vaga);
            }
            canal.fechar("Saiu da sala");
            if (!sala.emPartidaNativa) promoverEspectadores(sala);
            enviarJogadores(sala);
        } else {
            enviarErro(sala.vagas.get(vaga), "Tipo de mensagem desconhecido");
        }
    }

    @Override
    public synchronized void desconectar(CanalSala canal) {
        Ligacao l = ligacoes.remove(canal.id());
        Sala sala = l == null ? null : salas.get(l.codigo);
        Vaga vaga = sala == null ? null : sala.vagas.get(l.vaga);
        if (vaga == null || vaga.canal != canal) return;
        vaga.canal = null;
        sala.ultimaAtividade = clock.instant();
        if (sala.snes == null && l.vaga == 0) sala.anfitriaoAusenteDesde = sala.ultimaAtividade;
        if (sala.snes != null) {
            if (l.vaga == sala.vagaAnfitriao()) {
                if (!promoverSnes(sala)) pausarSnes(sala);
            } else {
                soltarVaga(sala, l.vaga);
                if (l.vaga < VAGAS_SNES) {
                    sala.snes.soltar(l.vaga);
                    if (sala.snes.emPartida()) enviarSnes(sala, sala.vagaAnfitriao(),
                            mapper.createObjectNode().put(TIPO, "snes-soltar").put(VAGA, l.vaga));
                }
            }
        }
        else if (l.vaga >= MAX_VAGAS) soltarVaga(sala, l.vaga);
        else if (l.vaga > 0 && !sala.permitePrivacidade()) vaga.reservaAte = sala.ultimaAtividade.plus(VALIDADE_BILHETE);
        // No controle remoto e para o anfitrião SNES, a vaga fica guardada; o espectador não guarda lugar.
        enviarJogadores(sala);
    }

    private boolean promoverSnes(Sala sala) {
        int anterior = sala.vagaAnfitriao();
        Integer nova = sala.vagas.entrySet().stream()
                .filter(e -> e.getKey() < VAGAS_SNES && e.getValue().canal != null && e.getKey() != anterior
                        && (!sala.snes.emPartida() || sala.snes.sincronizado(e.getKey())))
                .map(Map.Entry::getKey).findFirst().orElse(null);
        if (nova == null) return false;
        sala.snes.promover(nova);
        sala.snes.soltar(anterior);
        soltarVaga(sala, anterior);
        broadcast(sala, mapper.createObjectNode().put(TIPO, "snes-host").put(VAGA, nova)
                .put("proximo", sala.snes.proximo()).put("relogioServidor", sala.snes.relogioServidor()).toString());
        return true;
    }

    private void pausarSnes(Sala sala) {
        sala.snes.reiniciar();
        broadcast(sala, mapper.createObjectNode().put(TIPO, "snes-pausa").put("geracao", sala.snes.geracao()).toString());
    }

    /**
     * Fora de partida, cada espectador conectado, na ordem em que chegou à sala (e não pelo número da vaga, que é
     * reaproveitado), passa para a primeira vaga de jogador livre. Ele recebe {@code vaga} com o número novo.
     * Devolve se alguém mudou.
     */
    private boolean promoverEspectadores(Sala sala) {
        if (sala.snes != null) return false;
        boolean mudou = false;
        List<Map.Entry<Integer, Vaga>> fila = sala.vagas.entrySet().stream()
                .filter(en -> en.getKey() >= MAX_VAGAS && en.getValue().canal != null)
                .sorted(Comparator.comparingLong(en -> en.getValue().ordem))
                .map(en -> Map.entry(en.getKey(), en.getValue()))
                .collect(Collectors.toList());
        for (Map.Entry<Integer, Vaga> entrada : fila) {
            int e = entrada.getKey();
            Vaga espectador = entrada.getValue();
            Integer livre = null;
            for (int v = 1; v < MAX_VAGAS && livre == null; v++) if (!sala.vagas.containsKey(v)) livre = v;
            if (livre == null) break;
            espectador.jogoAssistido=null;
            // Muda a vaga sem liberar a reserva autoritativa do jogador que continua conectado.
            sala.vagas.remove(e);
            bilhetes.values().removeIf(b -> b.codigo.equals(sala.codigo) && b.vaga == e);
            sala.vagas.put(livre, espectador);
            ligacoes.put(espectador.canal.id(), new Ligacao(sala.codigo, livre));
            espectador.canal.enviar(mapper.createObjectNode().put(TIPO, "vaga").put(VAGA, livre).put("espectador", false).toString());
            mudou = true;
        }
        return mudou;
    }

    private void soltarVaga(Sala sala, int vaga) {
        if (sala.snes == null && !sala.permitePrivacidade() && vaga > 0 && vaga < MAX_VAGAS && sala.vagas.containsKey(vaga))
            sala.vagasNativasLiberadas.add(vaga);
        Vaga removida = sala.vagas.remove(vaga);
        if (removida != null) liberarReservaWilddraw(sala, removida);
        bilhetes.values().removeIf(b -> b.codigo.equals(sala.codigo) && b.vaga == vaga);
    }

    @Scheduled(fixedRate = 4)
    public void marcarRitmoSnes() {
        marcarRitmoSnes(System.nanoTime());
    }

    synchronized void marcarRitmoSnes(long agora) {
        for (Sala sala : salas.values()) {
            if (sala.snes == null || !sala.snes.relogioServidor() || sala.anfitriao().canal == null) continue;
            ObjectNode lote = sala.snes.quadroAgendado(agora, mapper);
            if (lote != null) broadcast(sala, lote.toString());
        }
    }

    @Override
    @Scheduled(fixedDelay = 60_000)
    public synchronized void limpar() {
        Instant agora = clock.instant();
        removerExpirados(agora);
        if (reservaWilddraw != null) for (Sala s : new ArrayList<>(salas.values())) {
            if (!s.permitePrivacidade()) continue;
            for (Map.Entry<Integer, Vaga> e : new ArrayList<>(s.vagas.entrySet())) {
                if (!salas.containsKey(s.codigo)) break;
                if (!e.getValue().saiuPartidaWilddraw) renovarReservaWilddraw(s,e.getKey(),e.getValue(),agora);
            }
        }
    }

    private void removerExpirados(Instant agora) {
        removerExpirados(agora, true);
    }

    /** Consultas mantem a limpeza efemera preexistente, mas nunca liberam reservas persistidas. */
    private void removerExpirados(Instant agora, boolean incluirWilddraw) {
        avisosWilddraw.limpar(agora);
        salas.values().forEach(s -> s.checkpointWilddraw.expirarPendente(agora));
        bilhetes.values().removeIf(b -> !agora.isBefore(b.expiraEm));
        for (Sala s : new ArrayList<>(salas.values())) {
            if (!incluirWilddraw && s.permitePrivacidade()) continue;
            if (expirouVazia(s, agora) || s.snes == null && agora.isAfter(s.criadaEm.plus(SALA_MAXIMA))) {
                fecharSala(s, "Sala encerrada por tempo");
            } else if (expirouSemAnfitriao(s, agora)) {
                fecharSala(s, "Sala encerrada por ausência do anfitrião");
            } else if (s.snes != null) {
                s.vagas.entrySet().removeIf(v -> v.getKey() != s.vagaAnfitriao() && v.getValue().canal == null
                        && (v.getValue().reservaAte == null || !agora.isBefore(v.getValue().reservaAte)));
            } else {
                if (liberarVagasNativasExpiradas(s, agora)) {
                    promoverEspectadores(s);enviarJogadores(s);
                }
                liberarPendentesNativos(s);
            }
        }
    }

    /** Reserva genérica de 60 s; Wilddraw conserva sua própria reserva por conta e checkpoint. */
    private static boolean reservaNativaVencida(Sala sala, int indice, Instant agora) {
        if (sala.snes != null || sala.permitePrivacidade() || indice <= 0 || indice >= MAX_VAGAS) return false;
        Vaga v = sala.vagas.get(indice);
        return v != null && v.canal == null && v.reservaAte != null && !agora.isBefore(v.reservaAte);
    }

    private boolean liberarVagasNativasExpiradas(Sala sala, Instant agora) {
        if (sala.snes != null || sala.permitePrivacidade() || sala.emPartidaNativa) return false;
        List<Integer> vencidas = sala.vagas.keySet().stream().filter(v -> reservaNativaVencida(sala, v, agora)).toList();
        vencidas.forEach(v -> soltarVaga(sala, v));
        return !vencidas.isEmpty();
    }

    private void liberarPendentesNativos(Sala s) {
        for (Map.Entry<Integer, Vaga> e : new ArrayList<>(s.vagas.entrySet())) {
            if (!salas.containsKey(s.codigo)) break;
            int numero = e.getKey();
            Vaga v = e.getValue();
            if (v.canal != null || bilhetes.values().stream()
                    .anyMatch(b -> b.codigo.equals(s.codigo) && b.vaga == numero && b.dono == v)) continue;
            if (numero >= MAX_VAGAS) {
                soltarVaga(s, numero);
            } else if (s.permitePrivacidade() && !v.admitidaWilddraw && !v.saiuPartidaWilddraw) {
                // Vaga nunca admitida nao pode renovar reserva indefinidamente.
                // Em partida, a identidade da vaga fica preservada; no lobby pode ser liberada.
                encerrarReservaWilddraw(s, numero, v);
            }
        }
    }

    private int vagasWilddrawVisiveis(Sala s, Instant agora) {
        return (int) s.vagas.entrySet().stream().filter(e -> e.getKey() < MAX_VAGAS
                && (s.emPartidaNativa || e.getValue().admitidaWilddraw || bilhetes.values().stream().anyMatch(b ->
                b.codigo.equals(s.codigo) && b.vaga == e.getKey() && b.dono == e.getValue() && agora.isBefore(b.expiraEm)))).count();
    }

    private static boolean salaExpirada(Sala s, Instant agora) {
        return expirouVazia(s, agora) || s.snes == null && agora.isAfter(s.criadaEm.plus(SALA_MAXIMA)) || expirouSemAnfitriao(s, agora);
    }

    /** Motor nativo roda no host; ping de outro jogador não pode manter uma sala órfã indefinidamente. */
    private static boolean expirouSemAnfitriao(Sala sala, Instant agora) {
        return sala.snes == null && sala.anfitriaoAusenteDesde != null
                && !agora.isBefore(sala.anfitriaoAusenteDesde.plus(SALA_OCIOSA));
    }

    private static boolean expirouVazia(Sala sala, Instant agora) {
        return !agora.isBefore(sala.ultimaAtividade.plus(sala.snes == null ? SALA_OCIOSA : SALA_SNES_OCIOSA))
                && sala.vagas.values().stream().noneMatch(v -> v.canal != null);
    }

    private void fecharSala(Sala sala, String motivo) {
        salas.remove(sala.codigo);
        sala.vagas.values().forEach(v -> liberarReservaWilddraw(sala, v));
        bilhetes.values().removeIf(b -> b.codigo.equals(sala.codigo));
        String aviso = mapper.createObjectNode().put(TIPO, "fechada").put("motivo", motivo).toString();
        for (Vaga v : sala.vagas.values()) {
            if (v.canal != null) {
                ligacoes.remove(v.canal.id());
                v.canal.enviar(aviso);
                v.canal.fechar(motivo);
                v.canal = null;
            }
        }
        log.info("Sala de games {} fechada: {}", sala.codigo, motivo);
    }

    private boolean dentroDoLimite(Vaga vaga, int limite) {
        long segundo = clock.millis() / 1000;
        if (vaga.janela != segundo) {
            vaga.janela = segundo;
            vaga.mensagens = 0;
        }
        vaga.mensagens++;
        return vaga.mensagens <= limite;
    }

    private Sala sala(String codigo) {
        return sala(codigo, false);
    }

    private Sala sala(String codigo, boolean somenteLeitura) {
        String c = codigo == null ? "" : codigo.trim().toUpperCase(Locale.ROOT);
        if (!CODIGO.matcher(c).matches()) throw new EntradaInvalidaException("Código da sala inválido");
        Instant agora = clock.instant();
        removerExpirados(agora, !somenteLeitura);
        Sala sala = salas.get(c);
        if (sala == null || salaExpirada(sala, agora)) throw new NaoEncontradoException("Sala não encontrada. Confira o código na tela grande.");
        return sala;
    }

    private static boolean mesmoDispositivo(Vaga vaga, Long idUsuario, String dispositivo) {
        return idUsuario.equals(vaga.idUsuario) && Objects.equals(dispositivo, vaga.dispositivo);
    }

    private static String dispositivoSnes(String dispositivo) {
        // Clientes antigos não mandam a chave e conservam suas vagas legadas.
        if (dispositivo != null && !DISPOSITIVO_SNES.matcher(dispositivo).matches()) {
            throw new EntradaInvalidaException("Identificador de dispositivo SNES inválido.");
        }
        return dispositivo;
    }

    private Vaga pessoa(Long idUsuario, String dispositivo) {
        AvatarDto a = avatares.buscar(idUsuario).orElse(null);
        String nome = a == null || a.getNmNome() == null ? "Jogador" : a.getNmNome();
        return new Vaga(idUsuario, nome, a == null ? null : a.getDsConfig(), dispositivo);
    }

    /** Uma autoridade declarada por gênero: host simula os nativos; SNES coordena entradas/relógio no servidor. */
    private GameSalaContratoDto contrato(Sala sala) {
        return sala.snes == null
                ? new GameSalaContratoDto(1, "nativo", "anfitriao", MAX_VAGAS, MAX_ESPECTADORES)
                : new GameSalaContratoDto(1, "snes", "servidor-entradas", VAGAS_SNES, MAX_ESPECTADORES_SNES);
    }

    private void reservarWilddraw(Sala s, Vaga v, Instant agora, boolean forcar) {
        if (reservaWilddraw == null || !s.permitePrivacidade()) return;
        if (!forcar && v.reservaWilddrawAte != null
                && agora.isBefore(v.reservaWilddrawAte.minus(WilddrawSalaReserva.VALIDADE.minus(WilddrawSalaReserva.RENOVAR)))) return;
        v.reservaWilddrawAte = reservaWilddraw.reservar(v.idUsuario, s.instanciaWilddraw, agora);
        v.novaTentativaWilddraw = null;
    }

    private boolean renovarReservaWilddraw(Sala s, int numero, Vaga v, Instant agora) {
        if (reservaWilddraw == null || !s.permitePrivacidade()) return true;
        if (v.saiuPartidaWilddraw) return false;
        if (v.novaTentativaWilddraw != null && agora.isBefore(v.novaTentativaWilddraw)
                && v.reservaWilddrawAte != null && agora.isBefore(v.reservaWilddrawAte)) return true;
        try { reservarWilddraw(s, v, agora, false); return true; }
        catch (ConflitoException conflito) { return encerrarReservaWilddraw(s, numero, v); }
        catch (RuntimeException indisponivel) {
            if (v.reservaWilddrawAte != null && agora.isBefore(v.reservaWilddrawAte)) {
                v.novaTentativaWilddraw = agora.plusSeconds(10);
                return true;
            }
        }
        return encerrarReservaWilddraw(s, numero, v);
    }

    private boolean encerrarReservaWilddraw(Sala s, int numero, Vaga v) {
        // Sem reserva vigente, a sala nao aceita novas entradas.
        if (numero == s.vagaAnfitriao()) fecharSala(s, "Reserva Wilddraw expirada");
        else {
            CanalSala anterior = v.canal;
            v.saiuPartidaWilddraw = true; v.canal = null;
            bilhetes.values().removeIf(b -> b.codigo.equals(s.codigo) && b.vaga == numero);
            if (anterior != null) { ligacoes.remove(anterior.id()); anterior.fechar("Reserva Wilddraw expirada"); }
            liberarReservaWilddraw(s, v);
            if (!s.emPartidaNativa) soltarVaga(s, numero);
            enviarJogadores(s);
        }
        return false;
    }

    private void liberarReservaWilddraw(Sala s,Vaga v) {
        if (reservaWilddraw == null || !s.permitePrivacidade() || v.reservaWilddrawAte == null) return;
        v.reservaWilddrawAte = null; v.novaTentativaWilddraw = null;
        try { reservaWilddraw.liberar(v.idUsuario,s.instanciaWilddraw); }
        catch (RuntimeException erro) { log.warn("Reserva Wilddraw sera liberada por expiracao."); }
    }
    /** O mesmo participante pode recuperar sua vaga; outra partida requer sair da anterior.
     * Quem saiu explicitamente nao fica preso ao bot que ainda ocupa sua vaga. */
    private Sala salaWilddrawDaConta(Long usuario) {
        for (Sala s : salas.values()) {
            if (s.permitePrivacidade() && s.vagas.values().stream()
                    .anyMatch(v -> usuario.equals(v.idUsuario) && !v.saiuPartidaWilddraw)) return s;
        }
        return null;
    }

    private static ConflitoException conflitoWilddrawAtiva() {
        return new ConflitoException("WILDDRAW_PARTIDA_ATIVA",
                "Já existe uma partida Wilddraw nesta conta. Retome pela sala atual ou encerre antes de abrir outra.");
    }

    private GameSalaDto ingresso(Sala sala, int vaga) {
        if (sala.permitePrivacidade()) {
            reservarWilddraw(sala, sala.vagas.get(vaga), clock.instant(), false);
            sala.vagas.get(vaga).saiuPartidaWilddraw = false;
        }
        if (sala.snes != null || sala.permitePrivacidade()) {
            bilhetes.values().removeIf(b -> b.codigo.equals(sala.codigo) && b.vaga == vaga);
        }
        String bilhete = novoBilhete();
        Instant expira = clock.instant().plus(VALIDADE_BILHETE);
        if (sala.snes != null) sala.vagas.get(vaga).reservaAte = expira;
        else if (!sala.permitePrivacidade() && vaga > 0 && vaga < MAX_VAGAS && sala.vagas.get(vaga).canal == null && sala.vagas.get(vaga).reservaAte == null) sala.vagas.get(vaga).reservaAte = expira;
        bilhetes.put(bilhete, new Bilhete(sala.codigo, vaga, sala.vagas.get(vaga), expira));
        return new GameSalaDto(sala.codigo, sala.jogo, vaga, vaga == sala.vagaAnfitriao(), bilhete,
                sala.snes != null ? vaga >= VAGAS_SNES : vaga >= MAX_VAGAS, contrato(sala));
    }

    private ArrayNode jogadores(Sala sala) {
        ArrayNode lista = mapper.createArrayNode();
        sala.vagas.forEach((v, vaga) -> {
            if (sala.snes == null ? v < MAX_VAGAS : v < VAGAS_SNES) lista.addObject().put(VAGA, v)
                    .put("idUsuario", vaga.idUsuario).put("nome", vaga.nome)
                    .put("avatar", vaga.avatar).put("conectado", vaga.canal != null);
        });
        return lista;
    }

    private static int vagasSnesConectadas(Sala sala) {
        int ativos = 0;
        for (Map.Entry<Integer, Vaga> entrada : sala.vagas.entrySet()) {
            if (entrada.getKey() < VAGAS_SNES && entrada.getValue().canal != null) ativos |= 1 << entrada.getKey();
        }
        return ativos;
    }

    private void enviarLobbySnes(Sala sala) {
        if (sala.snes == null) return;
        enviarSnes(sala, sala.vagaAnfitriao(), sala.snes.informarEstado(mapper.createObjectNode().put(TIPO, "snes-lobby")
                .put("podeComecar", sala.snes.podeIniciar(vagasSnesConectadas(sala)))));
    }

    private void enviarJogadores(Sala sala) {
        ObjectNode msg = mapper.createObjectNode().put(TIPO, "jogadores");
        msg.set("jogadores", jogadores(sala));
        int primeiroEspectador = sala.snes != null ? VAGAS_SNES : MAX_VAGAS;
        long espectadores = sala.vagas.entrySet().stream()
                .filter(e -> e.getKey() >= primeiroEspectador && e.getValue().canal != null).count();
        // Sempre manda a contagem, inclusive zero quando o último espectador sai.
        msg.put("espectadores", espectadores);
        if (sala.snes == null && sala.anfitriao().canal != null && ESPELHO_PUBLICO.contains(sala.jogo)) {
            ObjectNode host = msg.deepCopy();
            ArrayNode destinos = mapper.createArrayNode();
            sala.vagas.forEach((indice,v)->{if(indice>=MAX_VAGAS&&v.canal!=null)destinos.addObject().put("vaga",indice).put("ordem",v.ordem).put("conexao",v.conexaoEspectador);});
            host.set("espectadoresVagas",destinos);
            sala.vagas.forEach((indice,v)->{if(v.canal!=null)v.canal.enviar((indice==sala.vagaAnfitriao()?host:msg).toString());});
            // Envia metadados exclusivamente ao host; nenhum ID de conta ou envelope privado.
        } else broadcast(sala, msg.toString());
        enviarLobbySnes(sala);
    }

    private static void broadcast(Sala sala, String texto) {
        sala.vagas.values().forEach(v -> {
            if (v.canal != null) v.canal.enviar(texto);
        });
    }

    private void enviarErro(Vaga vaga, String mensagem) {
        if (vaga != null && vaga.canal != null) vaga.canal.enviar(erro(mensagem));
    }

    private String erro(String mensagem) {
        return mapper.createObjectNode().put(TIPO, "erro").put("m", mensagem).toString();
    }

    private String novoCodigo() {
        String codigo;
        do {
            StringBuilder sb = new StringBuilder(TAMANHO_CODIGO);
            for (int i = 0; i < TAMANHO_CODIGO; i++) sb.append(ALFABETO.charAt(aleatorio.nextInt(ALFABETO.length())));
            codigo = sb.toString();
        } while (salas.containsKey(codigo));
        return codigo;
    }

    private String novoBilhete() {
        byte[] bytes = new byte[32];
        aleatorio.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Para os testes: quantas salas estão abertas. */
    synchronized int salasAbertas() {
        return salas.size();
    }

    /** Para os testes: os bilhetes ainda válidos. */
    synchronized List<String> bilhetesGuardados() {
        return new ArrayList<>(bilhetes.keySet());
    }
}
