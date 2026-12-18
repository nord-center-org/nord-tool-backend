package br.com.nord_tool_backend.service.erros;

import io.sentry.Sentry;
import io.sentry.SentryEvent;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Envia os eventos ao Sentry (ADR-018). Só inicia o SDK com {@code NORD_ERROS_DSN}. Toda coleta automática fica
 * desligada (exceções não capturadas, breadcrumbs, sessões, traces, dados do servidor e do usuário): só sai o
 * que o {@code ErroMonitoradoServiceImpl} montar.
 */
@Slf4j
@Component
public class SentryColetorErrosProvider implements ColetorErrosProvider {

    private final boolean ativo;

    public SentryColetorErrosProvider(@Value("${nord-tool.erros.dsn:}") String dsn,
                                      @Value("${nord-tool.erros.ambiente:local}") String ambiente) {
        this.ativo = dsn != null && !dsn.isBlank();
        if (!ativo) {
            log.info("Captura de erros desligada: NORD_ERROS_DSN não definido");
            return;
        }
        Sentry.init(opcoes -> {
            opcoes.setDsn(dsn);
            opcoes.setEnvironment(ambiente);
            opcoes.setEnableExternalConfiguration(false);
            opcoes.setSendDefaultPii(false);
            opcoes.setAttachServerName(false);
            opcoes.setAttachStacktrace(false);
            opcoes.setAttachThreads(false);
            opcoes.setMaxBreadcrumbs(0);
            opcoes.setEnableUncaughtExceptionHandler(false);
            opcoes.setEnableAutoSessionTracking(false);
            opcoes.setEnableDeduplication(true);
            opcoes.setTracesSampleRate(null);
            opcoes.setSendModules(false);
            // Defesa extra: mesmo que algum caminho do SDK preencha, usuário, requisição e breadcrumbs não saem.
            opcoes.setBeforeSend((evento, dica) -> {
                evento.setUser(null);
                evento.setRequest(null);
                evento.setBreadcrumbs(null);
                evento.setServerName(null);
                return evento;
            });
        });
    }

    @Override
    public boolean ativo() {
        return ativo;
    }

    @Override
    public void enviar(SentryEvent evento) {
        Sentry.captureEvent(evento);
    }

    @PreDestroy
    void encerrar() {
        if (ativo) {
            Sentry.close();
        }
    }
}
