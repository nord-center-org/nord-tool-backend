package br.com.nord_tool_backend.service.erros;

import io.sentry.SentryEvent;

/** Destino dos eventos de erro (SPEC-06 E03). O evento chega pronto, montado por allowlist no serviço. */
public interface ColetorErrosProvider {

    /** Falso quando não há endereço de envio configurado: nada é enviado. */
    boolean ativo();

    void enviar(SentryEvent evento);
}
