package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.service.ProntidaoService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.health.actuate.endpoint.HealthDescriptor;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.boot.health.contributor.Status;
import org.springframework.stereotype.Service;

/** Lê o grupo readiness do Actuator: pronta só quando ele está UP. Sem o grupo, não se declara pronta. */
@Service
@RequiredArgsConstructor
public class ProntidaoServiceImpl implements ProntidaoService {

    private final HealthEndpoint health;

    @Override
    public boolean pronta() {
        HealthDescriptor readiness = health.healthForPath("readiness");
        return readiness != null && Status.UP.equals(readiness.getStatus());
    }
}
