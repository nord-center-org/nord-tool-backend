package br.com.nord_tool_backend.support;

import java.lang.reflect.Constructor;
import org.springframework.boot.health.actuate.endpoint.HealthDescriptor;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

/**
 * Cria um {@link HealthDescriptor} real para os testes. A classe é selada e o Mockito não a simula; a
 * implementação {@code IndicatedHealthDescriptor} só tem construtor de pacote, por isso a reflexão.
 */
public final class HealthDescritores {

    private HealthDescritores() {
    }

    public static HealthDescriptor com(Status status) {
        try {
            Class<?> classe = Class.forName("org.springframework.boot.health.actuate.endpoint.IndicatedHealthDescriptor");
            Constructor<?> construtor = classe.getDeclaredConstructor(Health.class);
            construtor.setAccessible(true);
            return (HealthDescriptor) construtor.newInstance(Health.status(status).build());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Não foi possível criar o HealthDescriptor de teste", e);
        }
    }
}
