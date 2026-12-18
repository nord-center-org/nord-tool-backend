package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.service.EmailService;
import br.com.nord_tool_backend.service.ProvedorEmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailServiceImpl implements EmailService {

    private final ProvedorEmailService provedor;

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
}
