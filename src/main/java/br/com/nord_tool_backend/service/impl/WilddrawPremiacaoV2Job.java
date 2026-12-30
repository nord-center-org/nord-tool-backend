package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.service.WilddrawCompeticaoOficialService;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Apuração automática explícita. A leitura de ranking e relíquias nunca altera o estado. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = {"wilddraw.competicao-v2.habilitada", "wilddraw.eventos.premiacao-habilitada"},
        havingValue = "true")
class WilddrawPremiacaoV2Job {
    private final WilddrawCompeticaoOficialService eventos;

    @Scheduled(fixedDelayString = "${wilddraw.eventos.premiacao-intervalo-ms:300000}")
    public void apurar() {
        eventos.apurarPendentes();
    }
}
