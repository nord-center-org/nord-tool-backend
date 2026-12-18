package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.service.ErroMonitoradoService;
import br.com.nord_tool_backend.service.erros.ColetorErrosProvider;
import io.sentry.SentryEvent;
import io.sentry.SentryLevel;
import io.sentry.protocol.Message;
import io.sentry.protocol.SentryException;
import io.sentry.protocol.SentryStackFrame;
import io.sentry.protocol.SentryStackTrace;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Monta o evento de erro por allowlist (SPEC-06 D2): classe do erro e frames (classe, método, arquivo e linha),
 * método HTTP, rota como padrão, {@code idCorrelacao} e versão. Não vão a mensagem da exceção, o usuário, o corpo,
 * os cabeçalhos nem os parâmetros. 4xx não gera evento.
 */
@Slf4j
@Service
public class ErroMonitoradoServiceImpl implements ErroMonitoradoService {

    static final String PACOTE_APLICACAO = "br.com.nord_tool_backend";
    static final String ROTA_DESCONHECIDA = "desconhecida";
    private static final int MAX_CAUSAS = 5;
    private static final int MAX_FRAMES = 50;

    private final ColetorErrosProvider coletor;
    private final String versao;

    public ErroMonitoradoServiceImpl(ColetorErrosProvider coletor, @Value("${nord-tool.erros.versao:local}") String versao) {
        this.coletor = coletor;
        this.versao = versao;
    }

    @Override
    public void registrar(Throwable erro, int status, String metodo, String rotaPadrao) {
        if (erro == null || status < 500 || !coletor.ativo()) {
            return;
        }
        try {
            coletor.enviar(montar(erro, metodo, rotaPadrao));
        } catch (RuntimeException falha) {
            log.warn("Falha ao enviar o erro para a captura de erros: {}", falha.getClass().getSimpleName());
        }
    }

    SentryEvent montar(Throwable erro, String metodo, String rotaPadrao) {
        String rota = rotaPadrao == null || rotaPadrao.isBlank() ? ROTA_DESCONHECIDA : rotaPadrao;
        String verbo = metodo == null ? "" : metodo;
        SentryEvent evento = new SentryEvent();
        evento.setLevel(SentryLevel.ERROR);
        evento.setRelease(versao);
        evento.setTransaction((verbo + " " + rota).trim());
        Message mensagem = new Message();
        mensagem.setFormatted(erro.getClass().getName());
        evento.setMessage(mensagem);
        evento.setTag("rota", rota);
        evento.setTag("metodo", verbo);
        String idCorrelacao = MDC.get(ApiResponseBody.MDC_ID_CORRELACAO);
        if (idCorrelacao != null) {
            evento.setTag("idCorrelacao", idCorrelacao);
        }
        evento.setExceptions(excecoes(erro));
        return evento;
    }

    /** Cadeia de causas, da mais externa para a mais interna, sem a mensagem de nenhuma. */
    private static List<SentryException> excecoes(Throwable erro) {
        List<SentryException> lista = new ArrayList<>();
        Throwable atual = erro;
        while (atual != null && lista.size() < MAX_CAUSAS) {
            SentryException excecao = new SentryException();
            excecao.setType(atual.getClass().getSimpleName());
            excecao.setModule(atual.getClass().getPackageName());
            excecao.setStacktrace(pilha(atual.getStackTrace()));
            lista.add(0, excecao);
            atual = atual.getCause() == atual ? null : atual.getCause();
        }
        return lista;
    }

    private static SentryStackTrace pilha(StackTraceElement[] elementos) {
        List<SentryStackFrame> frames = new ArrayList<>();
        for (int i = Math.min(elementos.length, MAX_FRAMES) - 1; i >= 0; i--) {
            StackTraceElement elemento = elementos[i];
            SentryStackFrame frame = new SentryStackFrame();
            frame.setModule(elemento.getClassName());
            frame.setFunction(elemento.getMethodName());
            frame.setFilename(elemento.getFileName());
            frame.setLineno(elemento.getLineNumber() > 0 ? elemento.getLineNumber() : null);
            frame.setInApp(elemento.getClassName().startsWith(PACOTE_APLICACAO));
            frames.add(frame);
        }
        return new SentryStackTrace(frames);
    }
}
