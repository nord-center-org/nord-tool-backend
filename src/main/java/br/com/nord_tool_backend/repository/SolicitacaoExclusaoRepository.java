package br.com.nord_tool_backend.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** SPEC-20 E05: pedidos de exclusão da conta. */
public interface SolicitacaoExclusaoRepository {
    Optional<Solicitacao> buscarAberta(Long idUsuario);
    void inserir(Long idUsuario, LocalDateTime pedido, LocalDateTime limite);
    /** Devolve false se o pedido já não estava em aberto. */
    boolean cancelar(Long id, LocalDateTime agora);

    /** Pedidos em aberto cujo prazo de cancelamento já passou (até 50 por rodada). */
    List<Vencida> vencidas(LocalDateTime agora);

    /**
     * Apaga os dados e os arquivos dos módulos pessoais, anonimiza o usuário e marca o pedido como executado, tudo numa
     * transação. Devolve quantos arquivos foram apagados, ou -1 se o pedido já não estava em aberto (nada muda).
     */
    int executar(Long id, Long idUsuario, String hashSenhaDescartavel, LocalDateTime agora);

    record Vencida(Long id, Long idUsuario, LocalDateTime limite) {
    }

    record Solicitacao(Long id, LocalDateTime pedido, LocalDateTime limite) {
    }
}
