package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.security.UsuarioAutenticado;

/**
 * Compartilhamento v2: guarda o texto que um salvamento vai substituir, para que nada se perca quando outra pessoa ou
 * outro aparelho salva por cima. Usado pelos services do Bloco de notas dentro da mesma transação do salvamento.
 */
public interface BlocoVersaoGuardaService {

    String DOCUMENTO_CADERNO = "DOCUMENTO_CADERNO";
    String ARQUIVO_BLOCO = "ARQUIVO_BLOCO";

    /**
     * Guarda {@code antes} quando ele muda e vale a pena: o texto encolheu muito, outra pessoa está salvando, ou a última
     * versão guardada já tem alguns minutos.
     */
    void antesDeSalvar(String recurso, Long id, int nrVersao, String antes, String depois, UsuarioAutenticado autor, int manter);

    /** Guarda sempre (antes de restaurar uma versão). */
    void guardar(String recurso, Long id, int nrVersao, String conteudo, UsuarioAutenticado autor, int manter);

    /** Ao excluir o arquivo. */
    void apagar(String recurso, Long id);
}
