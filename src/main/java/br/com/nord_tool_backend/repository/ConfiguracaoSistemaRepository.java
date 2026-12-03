package br.com.nord_tool_backend.repository;

import java.util.Optional;

/** Parâmetros do sistema (uma linha por chave), alterados só por administradores. */
public interface ConfiguracaoSistemaRepository {

    Optional<String> buscar(String chave);

    void salvar(String chave, String valor, Long idUsuario);

    void remover(String chave);
}
