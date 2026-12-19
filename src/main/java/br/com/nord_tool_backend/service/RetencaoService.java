package br.com.nord_tool_backend.service;

import java.util.Map;

/** SPEC-20 E08: expurgo automático dos dados que passaram do prazo do inventário. */
public interface RetencaoService {

    /**
     * Roda uma vez: no modo simulação só conta, no modo expurgo apaga. Registra e devolve o resumo.
     * {@code grupos} tem, por grupo, quantas linhas passaram do prazo (contadas ou apagadas), ou -1 se o grupo falhou.
     * {@code situacao} só é OK quando todos os grupos rodaram e o resumo foi gravado ({@code registrado}).
     */
    Resumo executar();

    record Resumo(String modo, String situacao, int total, Map<String, Integer> grupos, boolean registrado) {
    }
}
