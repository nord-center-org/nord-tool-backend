package br.com.nord_tool_backend.service.impl;

import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.Supplier;

/** Snapshot de leitura independente dos bloqueios e da configuração da transação de comando. */
final class WilddrawLeituraTransacional {
    private WilddrawLeituraTransacional() {}

    static <T> T executar(TransactionTemplate escrita, Supplier<T> consulta) {
        var leitura = new TransactionTemplate(escrita.getTransactionManager());
        leitura.setReadOnly(true);
        leitura.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        leitura.setTimeout(escrita.getTimeout());
        Integer isolamento = TransactionSynchronizationManager.getCurrentTransactionIsolationLevel();
        boolean snapshotExistente = TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isCurrentTransactionReadOnly()
                && isolamento != null
                && (isolamento == TransactionDefinition.ISOLATION_REPEATABLE_READ
                    || isolamento == TransactionDefinition.ISOLATION_SERIALIZABLE);
        leitura.setPropagationBehavior(snapshotExistente
                ? TransactionDefinition.PROPAGATION_REQUIRED : TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return leitura.execute(status -> consulta.get());
    }
}
