package br.com.nord_tool_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "wilddraw.eventos.premiacao-habilitada", havingValue = "true")
class WilddrawPremiacaoJob {
    private final WilddrawEventoServiceImpl eventos;

    @Scheduled(fixedDelayString = "${wilddraw.eventos.premiacao-intervalo-ms:300000}")
    public void apurar() {
        eventos.fecharPendentes();
    }
}
