package br.com.nord_tool_backend.service;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.List;

public interface GravacoesEstudioService {
    int PARTE = 2 * 1024 * 1024;

    @Getter
    @RequiredArgsConstructor
    final class Video {
        private final String id;
        private final String nome;
        private final String origem;
        private final String mime;
        private final int tamanho;
        private final long criadoEm;
        private final Double duracao;
        private final int partes;
        private final boolean pronto;
    }

    List<Video> listar();
    Video iniciar(String id, String nome, String origem, String mime, int tamanho, long criadoEm, Double duracao);
    void enviar(String id, int indice, byte[] bytes);
    byte[] baixar(String id, int indice);
    void apagar(String id);
}
