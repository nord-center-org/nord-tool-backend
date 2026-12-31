package br.com.nord_tool_backend.service.impl;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class WilddrawLeituraTransacionalGuardTest {
    @Test
    void consultaDeclaraSnapshotSomenteLeituraSemAlterarTemplateDeComando() {
        var manager = mock(PlatformTransactionManager.class);
        var status = new SimpleTransactionStatus();
        when(manager.getTransaction(any())).thenAnswer(invocacao -> {
            TransactionDefinition definicao = invocacao.getArgument(0);
            assertTrue(definicao.isReadOnly());
            assertEquals(TransactionDefinition.ISOLATION_REPEATABLE_READ, definicao.getIsolationLevel());
            assertEquals(TransactionDefinition.PROPAGATION_REQUIRES_NEW, definicao.getPropagationBehavior());
            assertEquals(9, definicao.getTimeout());
            return status;
        });
        var escrita = new TransactionTemplate(manager);
        escrita.setTimeout(9);

        assertEquals(42, WilddrawLeituraTransacional.executar(escrita, () -> 42));
        verify(manager).commit(status);
        assertFalse(escrita.isReadOnly());
        assertEquals(TransactionDefinition.ISOLATION_DEFAULT, escrita.getIsolationLevel());
        assertEquals(TransactionDefinition.PROPAGATION_REQUIRED, escrita.getPropagationBehavior());
    }
}
