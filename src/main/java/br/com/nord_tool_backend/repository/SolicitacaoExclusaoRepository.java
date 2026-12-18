package br.com.nord_tool_backend.repository;

import java.time.LocalDateTime;
import java.util.Optional;

/** SPEC-20 E05: pedidos de exclusão da conta. */
public interface SolicitacaoExclusaoRepository {
    Optional<Solicitacao> buscarAberta(Long idUsuario);
    void inserir(Long idUsuario, LocalDateTime pedido, LocalDateTime limite);
    /** Devolve false se o pedido já não estava em aberto. */
    boolean cancelar(Long id, LocalDateTime agora);

    record Solicitacao(Long id, LocalDateTime pedido, LocalDateTime limite) {
    }
}
