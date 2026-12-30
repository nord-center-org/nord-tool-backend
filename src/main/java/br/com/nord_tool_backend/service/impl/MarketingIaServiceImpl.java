package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.LimiteRequisicoesException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.MarketingIaForm;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.MarketingIaService;
import br.com.nord_tool_backend.service.marketing.ComfyCliente;
import br.com.nord_tool_backend.service.marketing.ReceitaIa;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.InputStream;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.random.RandomGenerator;

/**
 * Estúdio IA (Marketing v4). Monta o workflow do Open Higgsfield com o pedido da pessoa, manda para o ComfyUI e
 * acompanha o resultado. As gerações ficam só na memória do servidor (somem num reinício) e cada pessoa vê só as suas.
 */
@Service
public class MarketingIaServiceImpl implements MarketingIaService {
    static final int ATIVAS_POR_PESSOA = 2;
    static final int ATIVAS_NO_TOTAL = 6;
    static final int GUARDADAS_POR_PESSOA = 20;
    private static final Duration PRAZO = Duration.ofHours(2);
    private static final Duration RETENCAO = Duration.ofHours(24);
    private static final String NA_FILA = "NA_FILA";
    private static final String PRONTO = "PRONTO";
    private static final String FALHOU = "FALHOU";
    private static final Map<String, String> TIPOS = Map.of("png", "image/png", "jpg", "image/jpeg", "jpeg", "image/jpeg",
            "webp", "image/webp", "gif", "image/gif", "mp4", "video/mp4", "webm", "video/webm");

    private final AutorizacaoService autorizacao;
    private final ComfyCliente comfy;
    private final ObjectMapper json;
    private final boolean habilitado;
    private final Clock relogio;
    private final RandomGenerator sorteio;
    private final Map<String, Registro> registros = new ConcurrentHashMap<>();
    private final Map<ReceitaIa, JsonNode> workflows = new ConcurrentHashMap<>();

    @Autowired
    public MarketingIaServiceImpl(AutorizacaoService autorizacao, ComfyCliente comfy, ObjectMapper json,
                                  @Value("${nord-tool.marketing.ia.habilitado:false}") boolean habilitado) {
        this(autorizacao, comfy, json, habilitado, Clock.systemUTC(), new SecureRandom());
    }

    MarketingIaServiceImpl(AutorizacaoService autorizacao, ComfyCliente comfy, ObjectMapper json, boolean habilitado,
                           Clock relogio, RandomGenerator sorteio) {
        this.autorizacao = autorizacao;
        this.comfy = comfy;
        this.json = json;
        this.habilitado = habilitado;
        this.relogio = relogio;
        this.sorteio = sorteio;
    }

    @Override
    public Estudio estudio() {
        autorizacao.exigir(Modulo.MARKETING, Acao.LEITURA);
        List<Receita> receitas = Arrays.stream(ReceitaIa.values())
                .map(r -> new Receita(r.getId(), r.getNome(), r.getTipo().name(), r.getModelo(), r.getUso().name(),
                        r.getAviso(), r.bloqueada()))
                .toList();
        return new Estudio(ligado(), receitas);
    }

    @Override
    public Geracao gerar(MarketingIaForm form) {
        final long dono = autorizacao.exigir(Modulo.MARKETING, Acao.ESCRITA).getId();
        if (!ligado()) {
            throw new NegocioException("ESTUDIO_IA_DESLIGADO", "O Estúdio IA ainda não está ligado neste servidor.");
        }
        ReceitaIa receita = ReceitaIa.porId(form.getReceita())
                .orElseThrow(() -> new EntradaInvalidaException("Modelo desconhecido."));
        if (receita.bloqueada()) {
            throw new NegocioException("MODELO_NAO_COMERCIAL",
                    "Este modelo não permite uso comercial e fica bloqueado no Marketing.");
        }
        String prompt = form.getPrompt() == null ? "" : form.getPrompt().trim().replaceAll("\\s+", " ");
        if (prompt.length() < 3 || prompt.length() > 1500) {
            throw new EntradaInvalidaException("Descreva o que gerar em 3 a 1500 caracteres.");
        }
        Instant agora = relogio.instant();
        limpar(agora);
        synchronized (registros) {
            long ativas = registros.values().stream().filter(r -> NA_FILA.equals(r.estado)).count();
            long minhas = registros.values().stream().filter(r -> r.dono == dono && NA_FILA.equals(r.estado)).count();
            if (minhas >= ATIVAS_POR_PESSOA || ativas >= ATIVAS_NO_TOTAL) {
                throw new LimiteRequisicoesException("ESTUDIO_IA_OCUPADO",
                        "O Estúdio IA já está gerando o máximo de peças. Aguarde uma terminar.");
            }
            boolean vertical = !"QUADRADO".equals(form.getFormato());
            long semente = form.getSemente() != null ? form.getSemente() : sorteio.nextLong(2_147_483_648L);
            String promptId = comfy.enviar(montar(receita, prompt, vertical, semente));
            Registro r = new Registro(UUID.randomUUID().toString(), dono, receita, prompt, promptId, agora);
            registros.put(r.id, r);
            aparar(dono);
            return r.dto();
        }
    }

    @Override
    public List<Geracao> geracoes() {
        final long dono = autorizacao.exigir(Modulo.MARKETING, Acao.LEITURA).getId();
        Instant agora = relogio.instant();
        limpar(agora);
        List<Registro> minhas = registros.values().stream().filter(r -> r.dono == dono)
                .sorted(Comparator.comparing((Registro r) -> r.criadoEm).reversed()).toList();
        for (Registro r : minhas) {
            if (NA_FILA.equals(r.estado)) atualizar(r, agora);
        }
        return minhas.stream().map(Registro::dto).toList();
    }

    @Override
    public Arquivo arquivo(String id, int indice) {
        final long dono = autorizacao.exigir(Modulo.MARKETING, Acao.LEITURA).getId();
        Registro r = registros.get(id);
        if (r == null || r.dono != dono || !PRONTO.equals(r.estado) || indice < 0 || indice >= r.saidas.size()) {
            throw new NaoEncontradoException("Arquivo não encontrado.");
        }
        Saida s = r.saidas.get(indice);
        String extensao = s.arquivo.substring(s.arquivo.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        String tipo = TIPOS.get(extensao);
        if (tipo == null) throw new NaoEncontradoException("Arquivo não encontrado.");
        String nome = "NordTool-IA-" + r.id.substring(0, 8) + "-" + (indice + 1) + "." + extensao;
        return new Arquivo(nome, tipo, comfy.baixar(s.arquivo, s.subpasta, s.tipo));
    }

    private boolean ligado() {
        return habilitado && comfy.configurado();
    }

    /** Copia o workflow e põe o texto, a semente e o tamanho nos nós da receita. */
    JsonNode montar(ReceitaIa receita, String prompt, boolean vertical, long semente) {
        JsonNode original = workflows.computeIfAbsent(receita, this::carregar);
        ObjectNode wf = (ObjectNode) original.deepCopy();
        int[] tamanho = receita.tamanho(vertical);
        receita.getPrompt().forEach(alvo -> definir(wf, alvo, prompt));
        receita.getSemente().forEach(alvo -> definir(wf, alvo, semente));
        receita.getLargura().forEach(alvo -> definir(wf, alvo, tamanho[0]));
        receita.getAltura().forEach(alvo -> definir(wf, alvo, tamanho[1]));
        return wf;
    }

    private JsonNode carregar(ReceitaIa receita) {
        String caminho = "/marketing/open-higgsfield/" + receita.getWorkflow();
        try (InputStream in = MarketingIaServiceImpl.class.getResourceAsStream(caminho)) {
            if (in == null) throw new IllegalStateException("Workflow ausente: " + caminho);
            return json.readTree(in);
        } catch (IOException e) {
            throw new IllegalStateException("Workflow ilegível: " + caminho, e);
        }
    }

    private static void definir(ObjectNode wf, String alvo, Object valor) {
        int ponto = alvo.lastIndexOf('.');
        JsonNode no = wf.path(alvo.substring(0, ponto)).path("inputs");
        if (!(no instanceof ObjectNode entradas)) throw new IllegalStateException("Nó ausente no workflow: " + alvo);
        String campo = alvo.substring(ponto + 1);
        if (valor instanceof String texto) entradas.put(campo, texto);
        else entradas.put(campo, ((Number) valor).longValue());
    }

    private void atualizar(Registro r, Instant agora) {
        try {
            var entrada = comfy.historico(r.promptId);
            if (entrada.isEmpty()) {
                if (Duration.between(r.criadoEm, agora).compareTo(PRAZO) > 0) {
                    r.falhar("O servidor de IA não terminou em 2 horas.");
                }
                return;
            }
            JsonNode status = entrada.get().path("status");
            if ("error".equals(status.path("status_str").asString(""))) {
                r.falhar("O servidor de IA não conseguiu gerar. Confira se os pesos deste modelo estão instalados.");
                return;
            }
            List<Saida> saidas = saidas(entrada.get().path("outputs"));
            if (saidas.isEmpty()) {
                if (status.path("completed").asBoolean(false)) r.falhar("O servidor de IA terminou sem gerar arquivo.");
                return;
            }
            r.saidas = saidas;
            r.aviso = null;
            r.estado = PRONTO;
        } catch (NegocioException e) {
            r.aviso = e.getMessage();
        }
    }

    /** Arquivos de saída de todos os nós (imagens, vídeos e animações), na ordem em que o ComfyUI devolve. */
    private static List<Saida> saidas(JsonNode outputs) {
        List<Saida> lista = new ArrayList<>();
        for (JsonNode no : outputs) {
            for (JsonNode grupo : no) {
                if (!grupo.isArray()) continue;
                for (JsonNode item : grupo) {
                    String arquivo = item.path("filename").asString("");
                    if (!arquivo.isEmpty() && "output".equals(item.path("type").asString("output"))) {
                        lista.add(new Saida(arquivo, item.path("subfolder").asString(""), "output"));
                    }
                }
            }
        }
        return List.copyOf(lista);
    }

    private void limpar(Instant agora) {
        registros.values().removeIf(r -> Duration.between(r.criadoEm, agora).compareTo(RETENCAO) > 0);
    }

    private void aparar(long dono) {
        registros.values().stream().filter(r -> r.dono == dono && !NA_FILA.equals(r.estado))
                .sorted(Comparator.comparing((Registro r) -> r.criadoEm).reversed())
                .skip(GUARDADAS_POR_PESSOA).map(r -> r.id).toList().forEach(registros::remove);
    }

    private record Saida(String arquivo, String subpasta, String tipo) { }

    private static final class Registro {
        final String id;
        final long dono;
        final ReceitaIa receita;
        final String prompt;
        final String promptId;
        final Instant criadoEm;
        volatile String estado = NA_FILA;
        volatile String aviso;
        volatile List<Saida> saidas = List.of();

        Registro(String id, long dono, ReceitaIa receita, String prompt, String promptId, Instant criadoEm) {
            this.id = id;
            this.dono = dono;
            this.receita = receita;
            this.prompt = prompt;
            this.promptId = promptId;
            this.criadoEm = criadoEm;
        }

        void falhar(String motivo) {
            estado = FALHOU;
            aviso = motivo;
        }

        Geracao dto() {
            return new Geracao(id, receita.getId(), receita.getTipo().name(), prompt, estado, aviso, saidas.size(), criadoEm);
        }
    }
}
