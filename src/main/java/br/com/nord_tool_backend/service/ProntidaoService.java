package br.com.nord_tool_backend.service;

/** Diz se a aplicação está pronta para receber tráfego (SPEC-06 D1): o readiness do Actuator, banco incluído. */
public interface ProntidaoService {

    boolean pronta();
}
