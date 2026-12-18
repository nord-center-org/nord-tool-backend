package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.support.HealthDescritores;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.boot.health.contributor.Status;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** SPEC-06 E01 (D1): a prontidão segue o grupo readiness, que inclui o banco. */
class ProntidaoServiceImplTest {

    private final HealthEndpoint endpoint = mock(HealthEndpoint.class);
    private final ProntidaoServiceImpl service = new ProntidaoServiceImpl(endpoint);

    @Test
    void readinessUpEstaPronta() {
        when(endpoint.healthForPath("readiness")).thenReturn(HealthDescritores.com(Status.UP));
        assertTrue(service.pronta());
    }

    @Test
    void readinessForaDeUpNaoEstaPronta() {
        for (Status status : new Status[] {Status.DOWN, Status.OUT_OF_SERVICE, Status.UNKNOWN}) {
            when(endpoint.healthForPath("readiness")).thenReturn(HealthDescritores.com(status));
            assertFalse(service.pronta(), status.getCode());
        }
    }

    @Test
    void semReadinessNaoEstaPronta() {
        when(endpoint.healthForPath("readiness")).thenReturn(null);
        assertFalse(service.pronta());
    }
}
