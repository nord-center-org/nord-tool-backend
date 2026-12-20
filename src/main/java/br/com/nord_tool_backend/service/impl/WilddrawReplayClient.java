package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.FalhaInternaException;
import br.com.nord_tool_backend.exception.LimiteRequisicoesException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

@Component
class WilddrawReplayClient {
    private static final int MAX_TICKS = 60_000;
    private static final int MAX_QUADROS = 20_000;
    private static final Set<String> VARIAVEIS_PROCESSO = Set.of("PATH", "SYSTEMROOT", "WINDIR", "TEMP", "TMP");
    private final Semaphore vagas = new Semaphore(2);
    private final ObjectMapper json;
    private final String node;
    private final Path script;

    WilddrawReplayClient(ObjectMapper json,
                         @Value("${WILDDRAW_NODE_BIN:node}") String node,
                         @Value("${WILDDRAW_REPLAY_SCRIPT:scripts/wilddraw-evento-replay.cjs}") String script) {
        this.json = json;
        this.node = node;
        this.script = Path.of(script).toAbsolutePath().normalize();
    }

    void exigirScript() {
        if (!Files.isRegularFile(script) || !Files.isReadable(script) || !nodeDisponivel()) {
            throw new FalhaInternaException(new IOException("Verificador Wilddraw indisponível"));
        }
    }

    private boolean nodeDisponivel() {
        Path caminho = Path.of(node);
        if (caminho.isAbsolute() || caminho.getNameCount() > 1) {
            return Files.isRegularFile(caminho) && Files.isReadable(caminho);
        }
        String path = System.getenv("PATH");
        if (path == null) { return false; }
        String nome = File.separatorChar == 92 && !node.toLowerCase(Locale.ROOT).endsWith(".exe")
                ? node + ".exe" : node;
        for (String pasta : path.split(java.util.regex.Pattern.quote(File.pathSeparator))) {
            if (!pasta.isBlank() && Files.isRegularFile(Path.of(pasta.replace("\"", ""), nome))) {
                return true;
            }
        }
        return false;
    }

    static int validarQuadros(JsonNode quadros) {
        if (quadros == null || !quadros.isArray() || quadros.isEmpty() || quadros.size() > MAX_QUADROS) {
            throw replayInvalido();
        }
        int ticks = 0;
        for (JsonNode quadro : quadros) {
            if (!quadro.isArray() || quadro.size() != 5 || !inteiro(quadro.get(0), 1, MAX_TICKS)
                    || !inteiro(quadro.get(1), -127, 127) || !inteiro(quadro.get(2), -127, 127)
                    || !inteiro(quadro.get(3), 0, 3)) {
                throw replayInvalido();
            }
            JsonNode carta = quadro.get(4);
            int duracao = quadro.get(0).intValue();
            if (!carta.isNull() && (duracao != 1 || !carta.isTextual()
                    || !carta.asText().matches("[a-zA-Z0-9_-]{1,80}"))) {
                throw replayInvalido();
            }
            ticks += duracao;
            if (ticks > MAX_TICKS) {
                throw replayInvalido();
            }
        }
        return ticks;
    }

    int validar(WilddrawCalendario.Edicao edicao, JsonNode quadros) {
        exigirScript();
        if (!vagas.tryAcquire()) {
            throw new LimiteRequisicoesException("Validação ocupada. Tente finalizar novamente em instantes.");
        }
        Path arquivo = null;
        Process processo = null;
        try {
            var entrada = json.createObjectNode();
            entrada.put("modo", edicao.getModo());
            entrada.put("bioma", edicao.getBioma());
            entrada.put("semente", edicao.getSemente());
            entrada.put("limite", edicao.getLimite());
            entrada.set("quadros", quadros);
            arquivo = Files.createTempFile("wilddraw-replay-", ".json");
            json.writeValue(arquivo.toFile(), entrada);

            var comando = new ProcessBuilder(node, "--max-old-space-size=128", script.toString());
            comando.environment().keySet().removeIf(k -> !VARIAVEIS_PROCESSO.contains(k.toUpperCase(Locale.ROOT)));
            processo = comando.redirectInput(arquivo.toFile())
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if (!processo.waitFor(12, TimeUnit.SECONDS)) {
                throw new IOException("Tempo limite do verificador Wilddraw");
            }
            if (processo.exitValue() == 2) {
                throw replayInvalido();
            }
            if (processo.exitValue() != 0) {
                throw new IOException("Falha do verificador Wilddraw");
            }
            byte[] resposta = processo.getInputStream().readNBytes(1025);
            if (resposta.length > 1024) {
                throw new IOException("Resposta do verificador Wilddraw excede o limite");
            }
            JsonNode resultado = json.reader().with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .readTree(resposta);
            if (resultado == null || !resultado.isObject() || resultado.size() != 2
                    || !resultado.path("concluido").isBoolean()
                    || !inteiro(resultado.path("pontuacao"), 0, Integer.MAX_VALUE)) {
                throw new IOException("Resposta inválida do verificador Wilddraw");
            }
            if (!resultado.path("concluido").booleanValue()) {
                throw replayInvalido();
            }
            return resultado.path("pontuacao").intValue();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new FalhaInternaException(ex);
        } catch (IOException ex) {
            throw new FalhaInternaException(ex);
        } finally {
            if (processo != null) {
                processo.destroyForcibly();
                try { processo.getInputStream().close(); } catch (IOException ignored) { /* encerra pipe */ }
            }
            try {
                if (arquivo != null) { Files.deleteIfExists(arquivo); }
            } catch (IOException ignored) { /* apenas dados de controle do jogo */ }
            vagas.release();
        }
    }

    private static boolean inteiro(JsonNode no, int min, int max) {
        return no.isIntegralNumber() && no.canConvertToInt() && no.intValue() >= min && no.intValue() <= max;
    }

    private static EntradaInvalidaException replayInvalido() {
        return new EntradaInvalidaException("WILDDRAW_REPLAY_INVALIDO", "Replay inválido ou partida não concluída");
    }
}
