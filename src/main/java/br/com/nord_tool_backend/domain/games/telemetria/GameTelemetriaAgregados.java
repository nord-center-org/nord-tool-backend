package br.com.nord_tool_backend.domain.games.telemetria;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Núcleo de agregação volátil E339. Nenhuma conta, IP, sala, dispositivo ou
 * evento bruto entra no relato. Só marcas HMAC temporárias da guarda de
 * entrada são usadas até atingir cinco contas distintas por lote. Sem persistência.
 * Valores são relatos dos clientes, não prova de ranking nem de segurança.
 */
public final class GameTelemetriaAgregados {
    static final Set<String> JOGOS = Set.of("limiar", "bombas", "cartas", "duelo", "encaixe",
            "naval", "horda", "masmorra", "coroa", "espacial", "torres", "defesa", "pescaria",
            "mineracao", "kart", "tanques", "caos", "hexagonos", "fps", "cozinha", "ritmo",
            "chefao", "truco", "domino", "batata", "arkanoid", "micro", "parkour", "futebol",
            "fighter", "run", "reliquia", "tycoon");
    private static final Set<String> TELAS = Set.of("celular", "tablet", "computador");
    private static final Pattern VERSAO = Pattern.compile("(?:[0-9]{1,4}|[a-f0-9]{40})");
    private static final Pattern VERSAO_MARCA = Pattern.compile("[a-f0-9]{64}");
    private static final int MAX_CHAVES = 198;
    private static final int MAX_RELATOS = 100_000;
    private static final int MIN_CONTAS_PAINEL = 5;

    public record Relato(String jogo, String versao, String tela, Integer fpsMediana, Integer fpsPior5,
                  Integer cargaMsMediana, int partidas, int quedas) {}
    public record Chave(String jogo, String versao, String tela) {}
    public record Linha(Chave chave, int relatos, Integer mediaFpsMedianas, Integer mediaFpsPior5,
                 Integer mediaCargasMedianasMs, long partidas, long quedas) {}

    private static final class Media {
        long soma;
        int n;
        void incluir(Integer v) { if (v != null) { soma += v; n++; } }
        Integer valor() { return n == 0 ? null : (int) Math.round((double) soma / n); }
    }

    private static final class Lote {
        int relatos;
        long partidas, quedas;
        final Media fps = new Media(), pior = new Media(), carga = new Media();
        final Set<String> contasFps = new HashSet<>(), contasCarga = new HashSet<>();
        void incluir(Relato r, String marca) {
            if (r.fpsMediana() != null && contasFps.size() < MIN_CONTAS_PAINEL) contasFps.add(marca);
            if (r.cargaMsMediana() != null && contasCarga.size() < MIN_CONTAS_PAINEL) contasCarga.add(marca);
            relatos++;
            fps.incluir(r.fpsMediana());
            pior.incluir(r.fpsPior5());
            carga.incluir(r.cargaMsMediana());
            partidas += r.partidas();
            quedas += r.quedas();
        }
        void incorporar(Lote outro) {
            relatos += outro.relatos;
            partidas += outro.partidas;
            quedas += outro.quedas;
            // Uma coluna opcional exige cinco contribuintes próprios. Não publique
            // uma medida isolada mesmo se outros quatro relatos tiverem contadores.
            if (outro.contasFps.size() == MIN_CONTAS_PAINEL) {
                fps.soma += outro.fps.soma; fps.n += outro.fps.n;
                pior.soma += outro.pior.soma; pior.n += outro.pior.n;
            }
            if (outro.contasCarga.size() == MIN_CONTAS_PAINEL) {
                carga.soma += outro.carga.soma; carga.n += outro.carga.n;
            }
        }
    }

    private static final class Acumulador {
        final Lote publicado = new Lote();
        Lote pendente = new Lote();
        final Set<String> participantesPendentes = new HashSet<>();

        void incluir(Relato r, String marcaTemporaria) {
            pendente.incluir(r, marcaTemporaria);
            participantesPendentes.add(marcaTemporaria);
            // Cada atualização visível exige cinco contas distintas novas neste lote.
            // Evita que a diferença entre duas consultas revele o relato recém-chegado.
            if (participantesPendentes.size() == MIN_CONTAS_PAINEL) {
                publicado.incorporar(pendente);
                pendente = new Lote();
                participantesPendentes.clear();
            }
        }
    }

    private final Map<Chave, Acumulador> dados = new LinkedHashMap<>();

    private static boolean medida(Integer v, int minimo, int maximo) {
        return v == null || (v >= minimo && v <= maximo);
    }

    static boolean valido(Relato r) {
        return r != null && r.jogo() != null && JOGOS.contains(r.jogo())
                && r.versao() != null && VERSAO.matcher(r.versao()).matches()
                && r.tela() != null && TELAS.contains(r.tela())
                && medida(r.fpsMediana(), 1, 360) && medida(r.fpsPior5(), 1, 360)
                && medida(r.cargaMsMediana(), 0, 600_000)
                && (r.fpsMediana() == null) == (r.fpsPior5() == null)
                && (r.fpsPior5() == null || r.fpsPior5() <= r.fpsMediana())
                && r.partidas() >= 0 && r.partidas() <= 10_000
                && r.quedas() >= 0 && r.quedas() <= r.partidas()
                && (r.partidas() > 0 || r.fpsMediana() != null || r.cargaMsMediana() != null);
    }

    /** O chamador deve ensaiar a prova de consentimento e autenticação antes de conectar o núcleo. */
    synchronized boolean incluir(Relato r, boolean consentimentoVigente, String marcaTemporaria) {
        if (!consentimentoVigente || !valido(r) || marcaTemporaria == null || !VERSAO_MARCA.matcher(marcaTemporaria).matches()) return false;
        Chave chave = new Chave(r.jogo(), r.versao(), r.tela());
        Acumulador a = dados.get(chave);
        if (a == null) {
            if (dados.size() >= MAX_CHAVES) return false;
            a = new Acumulador();
            dados.put(chave, a);
        }
        if (a.publicado.relatos + a.pendente.relatos >= MAX_RELATOS) return false;
        a.incluir(r, marcaTemporaria);
        return true;
    }

    /** Apenas médias das medianas relatadas, nunca denominadas mediana global. */
    synchronized List<Linha> painel() {
        List<Linha> linhas = new ArrayList<>();
        dados.forEach((chave, a) -> {
            if (a.publicado.relatos > 0) {
                Lote l = a.publicado;
                linhas.add(new Linha(chave, l.relatos, l.fps.valor(), l.pior.valor(), l.carga.valor(),
                        l.partidas, l.quedas));
            }
        });
        return List.copyOf(linhas);
    }

    synchronized void limpar() { dados.clear(); }
}
