package br.com.nord_tool_backend.repository;

import java.time.LocalDateTime;

/** SPEC-20 E08: expurgo automático. Cada grupo tem uma query de contagem e uma de exclusão em query/retencao.properties. */
public interface RetencaoRepository {

    /** Grupos com prazo do inventário. A ordem é a da execução. */
    enum Grupo {
        EMAIL_CONFIRMACAO, SENHA_REDEFINICAO, APARELHO_REVOGADO, EMAIL_ENVIO, LUGIA_CONVERSA, ACESSO_AUDITORIA,
        COMPARTILHAMENTO_HISTORICO, RESUMO_RETENCAO
    }

    /** Quantas linhas do grupo passaram do prazo (anteriores a {@code antes}). */
    int contar(Grupo grupo, LocalDateTime antes);

    /** Apaga as linhas do grupo anteriores a {@code antes}, numa transação, e devolve quantas saíram. */
    int apagar(Grupo grupo, LocalDateTime antes);

    void registrar(LocalDateTime inicio, LocalDateTime fim, String situacao, int total, String resumoJson);
}
