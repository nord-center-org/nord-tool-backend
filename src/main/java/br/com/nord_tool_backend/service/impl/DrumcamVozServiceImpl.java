package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.DrumcamVozSalaDto;
import br.com.nord_tool_backend.dto.DrumcamVozSalaAbertaDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.DrumcamVozService;
import br.com.nord_tool_backend.websocket.CanalSala;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Autowired;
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
import java.util.List;
import java.util.stream.Collectors;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Sala de Voz do Estúdio Drumcam. Quem cria recebe um código curto; quem tem o código entra. Cada um abre o WebSocket
 * com um bilhete de uso único e recebe a lista de participantes ({@code roster}); o servidor só repassa o "sinal" do
 * WebRTC (oferta, resposta e candidatos) entre participantes da mesma sala. O áudio vai direto entre os navegadores.
 * <p>
 * Quem sai pelo botão ({@code {"t":"sair"}}) some da lista na hora. Quem cai continua na lista como desconectado por {@link #TOLERANCIA_QUEDA} e pode voltar com o mesmo id
 * ({@code retomar}); a sala some quando fica sem ninguém conectado por {@link #TOLERANCIA_SALA_VAZIA}.
 * Tudo vive em memória: num reinício do servidor as salas acabam e os músicos criam outra.
 */
@Service
public class DrumcamVozServiceImpl implements DrumcamVozService {

    static final int MAX_PARTICIPANTES = 8;
    static final int MAX_SALAS = 500;
    static final int MAX_SALAS_POR_PESSOA = 3;
    static final int MAX_BILHETES = 2_000;
    static final int MAX_SINAL = 64_000;
    static final int MAX_POR_SEGUNDO = 120;
    static final Duration VALIDADE_BILHETE = Duration.ofSeconds(60);
    static final Duration TOLERANCIA_QUEDA = Duration.ofSeconds(45);
    static final Duration TOLERANCIA_SALA_VAZIA = Duration.ofMinutes(2);
    /** Sem letras e números que se confundem (O/0, I/1). */
    static final String ALFABETO = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    static final int TAMANHO_CODIGO = 6;
    private static final String TIPO = "t";

    private static final class Bilhete {
        private final String sala;
        private final String participante;
        private final Long idUsuario;
        private final String nome;
        private final Instant expiraEm;

        private Bilhete(String sala, String participante, Long idUsuario, String nome, Instant expiraEm) {
            this.sala = sala;
            this.participante = participante;
            this.idUsuario = idUsuario;
            this.nome = nome;
            this.expiraEm = expiraEm;
        }
    }

    private static final class Participante {
        private final String id;
        private final Long idUsuario;
        private String nome;
        private CanalSala canal;
        private Instant caiuEm;
        private long janela;
        private int mensagens;

        private Participante(String id, Long idUsuario, String nome, Instant agora) {
            this.id = id;
            this.idUsuario = idUsuario;
            this.nome = nome;
            this.caiuEm = agora;
        }

        private boolean conectado() {
            return canal != null;
        }
    }

    private static final class Sala {
        private final String codigo;
        private final Long criador;
        private final String titulo;
        private final boolean listada;
        private final Instant criadaEm;
        private final Map<String, Participante> participantes = new LinkedHashMap<>();
        private Instant vaziaDesde;

        private Sala(String codigo, Long criador, String titulo, boolean listada, Instant agora) {
            this.codigo = codigo;
            this.criador = criador;
            this.titulo = titulo;
            this.listada = listada;
            this.criadaEm = agora;
            this.vaziaDesde = agora;
        }

        private long conectados() {
            return participantes.values().stream().filter(Participante::conectado).count();
        }
    }

    /** Onde cada conexão está. */
    private static final class Lugar {
        private final Sala sala;
        private final Participante participante;

        private Lugar(Sala sala, Participante participante) {
            this.sala = sala;
            this.participante = participante;
        }
    }

    private final AutorizacaoService autorizacao;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final GamesBanimentoVerificador banimentos;
    private final SecureRandom aleatorio;
    private final Map<String, Sala> salas = new HashMap<>();
    private final Map<String, Bilhete> bilhetes = new HashMap<>();
    private final Map<String, Lugar> conexoes = new HashMap<>();

    @Autowired
    public DrumcamVozServiceImpl(AutorizacaoService autorizacao, ObjectMapper mapper, Clock clock,
                                 GamesBanimentoVerificador banimentos) {
        this(autorizacao, mapper, clock, new SecureRandom(), banimentos);
    }

    DrumcamVozServiceImpl(AutorizacaoService autorizacao, ObjectMapper mapper, Clock clock, SecureRandom aleatorio,
                          GamesBanimentoVerificador banimentos) {
        this.banimentos = banimentos;
        this.autorizacao = autorizacao;
        this.mapper = mapper;
        this.clock = clock;
        this.aleatorio = aleatorio;
    }

    @Override
    public synchronized DrumcamVozSalaDto criar(String nome, String titulo, boolean listada) {
        Long eu = autorizacao.exigir(Modulo.REPERTORIO, Acao.LEITURA).getId();
        banimentos.exigirSemBanimento(eu); // SPEC-37 E04: banimento vale também na voz
        limpar();
        if (salas.size() >= MAX_SALAS) throw new EntradaInvalidaException("Muitas salas abertas agora. Tente de novo em instantes.");
        long minhas = salas.values().stream().filter(s -> s.criador.equals(eu)).count();
        if (minhas >= MAX_SALAS_POR_PESSOA) throw new EntradaInvalidaException("Você já tem " + MAX_SALAS_POR_PESSOA + " salas abertas. Saia de uma antes de criar outra.");
        String codigo;
        do {
            codigo = codigoNovo();
        } while (salas.containsKey(codigo));
        Sala sala = new Sala(codigo, eu, tituloLimpo(titulo), listada, clock.instant());
        salas.put(codigo, sala);
        return new DrumcamVozSalaDto(codigo, novoBilhete(sala, null, eu, nome));
    }

    @Override
    public synchronized List<DrumcamVozSalaAbertaDto> abertas() {
        autorizacao.exigir(Modulo.REPERTORIO, Acao.LEITURA);
        limpar();
        return salas.values().stream()
            .filter(s -> s.listada && s.conectados() > 0)
            .sorted(Comparator.<Sala>comparingInt(s -> s.participantes.size() >= MAX_PARTICIPANTES ? 1 : 0)
                .thenComparing(s -> s.criadaEm, Comparator.reverseOrder())
                .thenComparing(s -> s.codigo))
            .limit(100)
            .map(s -> new DrumcamVozSalaAbertaDto(s.codigo, s.titulo, s.conectados(),
                MAX_PARTICIPANTES, s.participantes.size() >= MAX_PARTICIPANTES))
            .collect(Collectors.toList());
    }

    @Override
    public synchronized DrumcamVozSalaDto entrar(String codigo, String nome, String retomar) {
        Long eu = autorizacao.exigir(Modulo.REPERTORIO, Acao.LEITURA).getId();
        banimentos.exigirSemBanimento(eu); // SPEC-37 E04: banimento vale também na voz
        limpar();
        Sala sala = salas.get(normalizar(codigo));
        if (sala == null) throw new NaoEncontradoException("Sala não encontrada. Confira o código.");
        Participante antigo = retomar == null ? null : sala.participantes.get(retomar);
        String participante = antigo != null && antigo.idUsuario.equals(eu) ? antigo.id : null;
        if (participante == null && sala.participantes.size() >= MAX_PARTICIPANTES) {
            throw new EntradaInvalidaException("A sala está cheia (" + MAX_PARTICIPANTES + " participantes).");
        }
        return new DrumcamVozSalaDto(sala.codigo, novoBilhete(sala, participante, eu, nome));
    }

    private String novoBilhete(Sala sala, String participante, Long idUsuario, String nome) {
        if (bilhetes.size() >= MAX_BILHETES) throw new EntradaInvalidaException("Muitas conexões abrindo agora. Tente de novo em instantes.");
        byte[] bytes = new byte[24];
        aleatorio.nextBytes(bytes);
        String bilhete = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        bilhetes.put(bilhete, new Bilhete(sala.codigo, participante, idUsuario, nomeLimpo(nome), clock.instant().plus(VALIDADE_BILHETE)));
        return bilhete;
    }

    @Override
    public synchronized void conectar(String bilhete, CanalSala canal) {
        Bilhete b = bilhete == null ? null : bilhetes.remove(bilhete);
        if (b == null || clock.instant().isAfter(b.expiraEm)) {
            recusar(canal, "Bilhete inválido ou vencido. Entre na sala de novo.");
            return;
        }
        String bloqueio = banimentos.bloqueio(b.idUsuario).orElse(null);
        if (bloqueio != null) { // SPEC-37 E04: banimento vigente na admissão, mesmo com ingresso emitido antes
            recusar(canal, bloqueio);
            return;
        }
        Sala sala = salas.get(b.sala);
        if (sala == null) {
            recusar(canal, "A sala foi encerrada.");
            return;
        }
        Participante p = b.participante == null ? null : sala.participantes.get(b.participante);
        if (p == null) {
            if (sala.participantes.size() >= MAX_PARTICIPANTES) {
                recusar(canal, "A sala está cheia (" + MAX_PARTICIPANTES + " participantes).");
                return;
            }
            p = new Participante(idNovo(), b.idUsuario, b.nome, clock.instant());
            sala.participantes.put(p.id, p);
        } else if (p.canal != null) {
            // Voltou por outra conexão (a anterior ainda não tinha caído): a nova assume.
            conexoes.remove(p.canal.id());
            p.canal.fechar("Você entrou na sala por outra conexão.");
        }
        p.nome = b.nome;
        p.canal = canal;
        banimentos.registrarParticipacao("SALA_VOZ", sala.codigo, sala, p.idUsuario);
        p.caiuEm = null;
        sala.vaziaDesde = null;
        conexoes.put(canal.id(), new Lugar(sala, p));
        avisar(sala);
    }

    @Override
    public synchronized void receber(CanalSala canal, String mensagem) {
        Lugar lugar = conexoes.get(canal.id());
        if (lugar == null) return;
        if (mensagem == null || mensagem.length() > MAX_SINAL) {
            canal.fechar("Mensagem grande demais.");
            return;
        }
        if (!dentroDoLimite(lugar.participante)) return;
        JsonNode m;
        try {
            m = mapper.readTree(mensagem);
        } catch (JacksonException e) {
            return;
        }
        if (m == null || !m.isObject()) return;
        String tipo = m.path(TIPO).asString("");
        if ("sair".equals(tipo)) {
            sair(lugar);
            return;
        }
        if (!"sinal".equals(tipo)) return; // "ping" só mantém viva.
        JsonNode dados = m.path("dados");
        if (!dados.isObject()) return;
        Participante para = lugar.sala.participantes.get(m.path("para").asString(""));
        if (para == null || para == lugar.participante || !para.conectado()) return;
        ObjectNode saida = mapper.createObjectNode().put(TIPO, "sinal").put("de", lugar.participante.id);
        saida.set("dados", dados);
        para.canal.enviar(saida.toString());
    }

    /** Saiu pelo botão: some da lista na hora (sem esperar a tolerância de queda). */
    private void sair(Lugar lugar) {
        conexoes.remove(lugar.participante.canal.id());
        lugar.sala.participantes.remove(lugar.participante.id);
        lugar.participante.canal = null;
        if (lugar.sala.conectados() == 0) lugar.sala.vaziaDesde = clock.instant();
        avisar(lugar.sala);
    }

    @Override
    public synchronized void desconectar(CanalSala canal) {
        Lugar lugar = conexoes.remove(canal.id());
        if (lugar == null || lugar.participante.canal != canal) return;
        Instant agora = clock.instant();
        lugar.participante.canal = null;
        lugar.participante.caiuEm = agora;
        if (lugar.sala.conectados() == 0) lugar.sala.vaziaDesde = agora;
        avisar(lugar.sala);
    }

    @Override
    @Scheduled(fixedDelay = 15_000L)
    public synchronized void limpar() {
        Instant agora = clock.instant();
        bilhetes.values().removeIf(b -> agora.isAfter(b.expiraEm));
        for (Sala sala : new ArrayList<>(salas.values())) {
            if (sala.vaziaDesde != null && agora.isAfter(sala.vaziaDesde.plus(TOLERANCIA_SALA_VAZIA))) {
                salas.remove(sala.codigo);
                continue;
            }
            boolean saiu = sala.participantes.values()
                .removeIf(p -> !p.conectado() && p.caiuEm != null && agora.isAfter(p.caiuEm.plus(TOLERANCIA_QUEDA)));
            if (saiu) avisar(sala);
        }
    }

    /** Cada um recebe a lista com o próprio id em {@code eu}. */
    private void avisar(Sala sala) {
        ObjectNode msg = mapper.createObjectNode().put(TIPO, "roster");
        ArrayNode lista = msg.putArray("participantes");
        for (Participante p : sala.participantes.values()) {
            lista.addObject().put("id", p.id).put("nome", p.nome).put("conectado", p.conectado());
        }
        for (Participante p : new ArrayList<>(sala.participantes.values())) {
            if (p.conectado()) p.canal.enviar(msg.put("eu", p.id).toString());
        }
    }

    private void recusar(CanalSala canal, String motivo) {
        canal.enviar(mapper.createObjectNode().put(TIPO, "erro").put("mensagem", motivo).toString());
        canal.fechar(motivo);
    }

    private boolean dentroDoLimite(Participante p) {
        long segundo = clock.millis() / 1000;
        if (segundo != p.janela) {
            p.janela = segundo;
            p.mensagens = 0;
        }
        return ++p.mensagens <= MAX_POR_SEGUNDO;
    }

    private String codigoNovo() {
        StringBuilder sb = new StringBuilder(TAMANHO_CODIGO);
        for (int i = 0; i < TAMANHO_CODIGO; i++) sb.append(ALFABETO.charAt(aleatorio.nextInt(ALFABETO.length())));
        return sb.toString();
    }

    private String idNovo() {
        byte[] bytes = new byte[9];
        aleatorio.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String normalizar(String codigo) {
        return codigo == null ? "" : codigo.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }

    private static String tituloLimpo(String titulo) {
        String n = titulo == null ? "" : titulo.replaceAll("[\\p{Cntrl}<>]", "").trim();
        return n.isEmpty() ? "Sala de voz" : n.substring(0, Math.min(n.length(), 60));
    }

    private static String nomeLimpo(String nome) {
        String n = nome == null ? "" : nome.replaceAll("[\\p{Cntrl}<>]", "").trim();
        if (n.isEmpty()) return "Músico";
        return n.length() > 60 ? n.substring(0, 60) : n;
    }
}
