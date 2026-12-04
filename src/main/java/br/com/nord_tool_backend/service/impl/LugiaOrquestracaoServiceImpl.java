package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.LugiaOrquestracaoService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.LinkOption;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@ConditionalOnProperty(name = "nord-tool.lugia.orquestracao.habilitada", havingValue = "true")
public class LugiaOrquestracaoServiceImpl implements LugiaOrquestracaoService {
    private static final Pattern ID = Pattern.compile("[0-9a-f-]{36}");
    private static final Duration JANELA = Duration.ofMinutes(12);
    private static final String EM_EXECUCAO = "EM_EXECUCAO";
    private static final String AGUARDANDO = "AGUARDANDO";
    private static final String CANCELADA = "CANCELADA";
    private static final Set<String> FINAIS = Set.of("CONCLUIDA", "INDISPONIVEL", "FALHOU");
    private static final Map<String, String> PAPEIS = Map.of(
            "codex", "Proponha implementação e testes; não edite arquivos.",
            "claude", "Revise a arquitetura e aponte riscos e regressões.",
            "gemini", "Pesquise alternativas e prepare uma segunda opinião.",
            "opencode", "Monte um roteiro de testes de aceitação e casos de borda."
    );

    private final Path raiz;
    private final ObjectMapper json;
    private final AutorizacaoService autorizacao;
    private final Clock relogio;

    @Autowired
    public LugiaOrquestracaoServiceImpl(@Value("${nord-tool.lugia.orquestracao.diretorio}") String dir,
                                       ObjectMapper json, AutorizacaoService autenticacao) {
        this(dir, json, autenticacao, Clock.systemUTC());
    }

    LugiaOrquestracaoServiceImpl(String dir, ObjectMapper json, AutorizacaoService autenticacao, Clock relogio) {
        if (dir.isBlank()) throw new IllegalArgumentException("Diretório da orquestração obrigatório");
        this.raiz = Path.of(dir).toAbsolutePath().normalize();
        this.json = json;
        this.autorizacao = autenticacao;
        this.relogio = relogio;
    }

    @Override public synchronized List<Pedido> listar() throws IOException {
        return lerPedidos(dono()).stream().limit(50).collect(Collectors.toList());
    }

    @Override public synchronized Pedido criar(String tarefa, List<String> provedores) throws IOException {
        final long idDono = dono();
        final String escopo = normalizar(tarefa, 3200);
        if (provedores == null || provedores.isEmpty() || provedores.size() > PAPEIS.size()
                || provedores.stream().anyMatch(p -> p == null || !PAPEIS.containsKey(p))) {
            throw new EntradaInvalidaException("Selecione pelo menos um agente válido.");
        }
        Path pasta = pasta(idDono);
        if (lerPedidos(idDono).stream().filter(this::pendente).count() >= 12) {
            throw new EntradaInvalidaException("Já existem 12 pedidos pendentes.");
        }
        try (Stream<Path> arquivos = Files.list(pasta)) {
            if (arquivos.filter(LugiaOrquestracaoServiceImpl::jsonNormal).limit(501).count() >= 500) {
                throw new EntradaInvalidaException("A fila chegou à capacidade deste ambiente.");
            }
        }
        Pedido pedido = new Pedido();
        pedido.setId(UUID.randomUUID().toString());
        pedido.setTarefa(escopo);
        pedido.setCriadoEm(relogio.instant());
        pedido.setEtapas(new LinkedHashSet<>(provedores).stream().map(p -> {
            Etapa etapa = new Etapa();
            etapa.setProvedor(p);
            etapa.setFinalidade(PAPEIS.get(p));
            etapa.setEstado(AGUARDANDO);
            return etapa;
        }).collect(Collectors.toList()));
        salvar(idDono, pedido);
        return pedido;
    }

    @Override public synchronized Pedido aprovar(String id) throws IOException {
        final long idDono = dono();
        Pedido p = ler(idDono, id);
        if (p.isCancelado()) throw new EntradaInvalidaException("Pedido cancelado.");
        p.setAprovado(true);
        salvar(idDono, p);
        return p;
    }

    @Override public synchronized Pedido cancelar(String id) throws IOException {
        final long idDono = dono();
        Pedido p = ler(idDono, id);
        p.setCancelado(true);
        p.getEtapas().stream().filter(e -> AGUARDANDO.equals(e.getEstado())).forEach(e -> e.setEstado(CANCELADA));
        salvar(idDono, p);
        return p;
    }

    @Override public synchronized Trabalho reservar(String provedor) throws IOException {
        final long idDono = dono();
        if (provedor == null || !PAPEIS.containsKey(provedor)) {
            throw new EntradaInvalidaException("Agente inválido.");
        }
        List<Pedido> pedidos = lerPedidos(idDono);
        if (pedidos.stream().anyMatch(p -> p.getEtapas().stream()
                .anyMatch(e -> provedor.equals(e.getProvedor()) && EM_EXECUCAO.equals(e.getEstado())))) return null;
        Collections.reverse(pedidos);
        Trabalho escolhido = null;
        for (Iterator<Pedido> it = pedidos.iterator(); escolhido == null && it.hasNext();) {
            Pedido p = it.next();
            if (!p.isAprovado() || p.isCancelado()) continue;
            Optional<Etapa> achou = p.getEtapas().stream()
                    .filter(e -> provedor.equals(e.getProvedor()) && AGUARDANDO.equals(e.getEstado())).findFirst();
            if (!achou.isPresent()) continue;
            Etapa e = achou.get();
            String segredo = UUID.randomUUID().toString();
            e.setEstado(EM_EXECUCAO);
            e.setPrazo(relogio.instant().plus(JANELA));
            e.setSegredo(segredo);
            salvar(idDono, p);
            Trabalho t = new Trabalho();
            t.setId(p.getId());
            t.setProvedor(provedor);
            t.setFinalidade(e.getFinalidade());
            t.setTarefa(p.getTarefa());
            t.setReserva(segredo);
            escolhido = t;
        }
        return escolhido;
    }

    @Override public synchronized void concluir(String id, String provedor, String reserva, String estado, String resultado)
            throws IOException {
        final long idDono = dono();
        if (estado == null || !FINAIS.contains(estado) || reserva == null || !ID.matcher(reserva).matches()) {
            throw new EntradaInvalidaException("Conclusão inválida.");
        }
        Pedido p = ler(idDono, id);
        Etapa e = p.getEtapas().stream().filter(a -> a.getProvedor().equals(provedor)).findFirst()
                .orElseThrow(() -> new NaoEncontradoException("Etapa não encontrada."));
        if (!EM_EXECUCAO.equals(e.getEstado()) || !reserva.equals(e.getSegredo())
                || e.getPrazo() == null || !relogio.instant().isBefore(e.getPrazo())) {
            throw new EntradaInvalidaException("O executor não tem mais a reserva desta etapa.");
        }
        e.setResultado(normalizar(resultado, 12000));
        e.setEstado(estado);
        e.setSegredo(null);
        e.setPrazo(null);
        salvar(idDono, p);
    }

    private List<Pedido> lerPedidos(long idDono) throws IOException {
        Path base = pasta(idDono);
        List<Pedido> lista = new ArrayList<>();
        try (Stream<Path> arquivos = Files.list(base)) {
            for (Path p : arquivos.filter(LugiaOrquestracaoServiceImpl::jsonNormal).collect(Collectors.toList())) {
                Pedido pedido = decodificar(p);
                boolean alterado = false;
                for (Etapa e : pedido.getEtapas()) {
                    if (EM_EXECUCAO.equals(e.getEstado()) && e.getPrazo() != null && !relogio.instant().isBefore(e.getPrazo())) {
                        e.setEstado("INDETERMINADA");
                        e.setSegredo(null);
                        e.setPrazo(null);
                        alterado = true;
                    }
                }
                if (alterado) salvar(idDono, pedido);
                lista.add(pedido);
            }
        }
        lista.sort(Comparator.comparing(Pedido::getCriadoEm).reversed());
        return lista;
    }

    private Pedido ler(long idDono, String id) throws IOException {
        if (id == null || !ID.matcher(id).matches()) throw new NaoEncontradoException("Pedido não encontrado.");
        Path caminho = pasta(idDono).resolve(id + ".json");
        if (!jsonNormal(caminho)) throw new NaoEncontradoException("Pedido não encontrado.");
        return decodificar(caminho);
    }

    private Pedido decodificar(Path p) throws IOException {
        JsonNode n = json.readTree(p.toFile());
        Pedido pedido = json.treeToValue(n.get("pedido"), Pedido.class);
        JsonNode segredos = n.path("reservas");
        pedido.getEtapas().forEach(e -> e.setSegredo(segredos.path(e.getProvedor()).asText(null)));
        return pedido;
    }

    private void salvar(long idDono, Pedido p) throws IOException {
        Path base = pasta(idDono);
        Path temp = Files.createTempFile(base, ".fila-", ".tmp");
        try {
            ObjectNode n = json.createObjectNode();
            n.set("pedido", json.valueToTree(p));
            ObjectNode reservas = n.putObject("reservas");
            p.getEtapas().stream().filter(e -> e.getSegredo() != null)
                    .forEach(e -> reservas.put(e.getProvedor(), e.getSegredo()));
            json.writeValue(temp.toFile(), n);
            Files.move(temp, base.resolve(p.getId() + ".json"), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private Path pasta(long idDono) throws IOException {
        return Files.createDirectories(raiz.resolve(Long.toString(idDono)));
    }
    private long dono() { return autorizacao.exigir(Modulo.LUGIA, Acao.ADMIN).getId(); }
    private boolean pendente(Pedido p) {
        return p.getEtapas().stream().anyMatch(e -> Set.of(AGUARDANDO, EM_EXECUCAO).contains(e.getEstado()));
    }
    private static boolean jsonNormal(Path p) {
        return p.getFileName().toString().endsWith(".json") && Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS);
    }
    private static String normalizar(String valor, int max) {
        if (valor == null || valor.isBlank() || valor.length() > max) throw new EntradaInvalidaException("Texto inválido ou muito longo.");
        return valor.trim();
    }
}
