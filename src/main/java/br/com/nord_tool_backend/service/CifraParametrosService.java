package br.com.nord_tool_backend.service;

/**
 * SPEC-38 E01: cifra o conteúdo que espera na fila de e-mail (link com token, por exemplo), para ele não ficar em texto
 * no banco. Devolve null em vez de lançar quando o texto não abre (chave trocada ou conteúdo adulterado).
 */
public interface CifraParametrosService {

    String cifrar(String texto);

    String decifrar(String cifrado);
}
