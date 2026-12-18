package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.repository.EmailFilaRepository;
import br.com.nord_tool_backend.service.CifraParametrosService;
import br.com.nord_tool_backend.service.EmailService;
import br.com.nord_tool_backend.service.ProvedorEmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailServiceImpl implements EmailService {

    /** Separa assunto e texto dentro do conteúdo cifrado (não aparece em nenhum dos dois). */
    static final char SEPARADOR = '\u0000';

    private final ProvedorEmailService provedor;
    private final EmailFilaRepository fila;
    private final CifraParametrosService cifra;
    private final Clock clock;

    @Override
    public boolean configurado() {
        return provedor.configurado();
    }

    @Override
    public boolean enviar(String para, String assunto, String texto) {
        ProvedorEmailService.ResultadoEnvio r = provedor.enviar(para, assunto, texto);
        if (r.situacao() == ProvedorEmailService.Situacao.NAO_CONFIGURADO) {
            log.warn("E-mail não enviado (envio não configurado): assunto '{}'", assunto);
        } else if (!r.enviado()) {
            // Falha de envio não pode revelar se o e-mail existe nem derrubar a requisição.
            log.warn("Falha ao enviar e-mail '{}': {}", assunto, r.erro());
        }
        return r.enviado();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void enfileirar(String para, String modelo, String assunto, String texto) {
        fila.enfileirar(para, modelo, cifra.cifrar(assunto + SEPARADOR + texto), LocalDateTime.now(clock));
    }
}
