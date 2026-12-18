package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.ExportacaoPreparadaDto;

import java.io.IOException;
import java.io.OutputStream;
import java.util.List;

/** SPEC-20 E04: exportar os dados do titular num ZIP, completo ou por módulo. */
public interface ExportacaoDadosService {
    /** Módulos que podem ser baixados um por vez. */
    List<String> modulos();

    /**
     * Confere o login e o módulo e, na exportação completa ({@code modulo} vazio), o limite de uma a cada 24 horas.
     * Roda antes de a resposta começar, para os erros voltarem com o código certo.
     */
    ExportacaoPreparadaDto preparar(String modulo);

    /** Escreve o ZIP direto na saída, módulo a módulo. A completa só conta para o limite se chegar ao fim. */
    void escrever(ExportacaoPreparadaDto exportacao, OutputStream saida) throws IOException;
}
