package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.repository.EmailFilaRepository;
import br.com.nord_tool_backend.service.CifraParametrosService;
import br.com.nord_tool_backend.service.EmailService;
import br.com.nord_tool_backend.service.ModeloEmailService;
import br.com.nord_tool_backend.service.ModeloEmailService.EmailRenderizado;
import br.com.nord_tool_backend.service.ModeloEmailService.Modelo;
import br.com.nord_tool_backend.service.ProvedorEmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailServiceImpl implements EmailService {

    /** Formato da E01 (assunto e texto separados por este caractere): só para o que ainda estiver na fila no deploy. */
    static final char SEPARADOR = '\u0000';

    private final ProvedorEmailService provedor;
    private final EmailFilaRepository fila;
    private final CifraParametrosService cifra;
    private final ModeloEmailService modelos;
    private final ObjectMapper mapper;
    private final Clock clock;

    @Override
    public boolean configurado() {
        return provedor.configurado();
    }

    @Override
    public boolean enviar(String para, Modelo modelo, Map<String, String> parametros) {
        EmailRenderizado e = modelos.renderizar(modelo, parametros);
        ProvedorEmailService.ResultadoEnvio r = provedor.enviar(para, e.assunto(), e.texto(), e.html());
        if (r.situacao() == ProvedorEmailService.Situacao.NAO_CONFIGURADO) {
            log.warn("E-mail não enviado (envio não configurado): {}", modelo);
        } else if (!r.enviado()) {
            // Falha de envio não pode revelar se o e-mail existe nem derrubar a requisição.
            log.warn("Falha ao enviar e-mail {}: {}", modelo, r.erro());
        }
        return r.enviado();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void enfileirar(String para, Modelo modelo, Map<String, String> parametros) {
        modelos.renderizar(modelo, parametros);
        fila.enfileirar(para, modelo.name(), cifra.cifrar(mapper.writeValueAsString(parametros == null ? Map.of() : parametros)),
                LocalDateTime.now(clock));
    }
}
