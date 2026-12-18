package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.service.ProvedorEmailService;
import br.com.nord_tool_backend.service.ProvedorEmailService.ResultadoEnvio;
import br.com.nord_tool_backend.service.ProvedorEmailService.Situacao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EmailServiceImplTest {

    private ProvedorEmailService provedor;
    private EmailServiceImpl service;

    @BeforeEach
    void setUp() {
        provedor = mock(ProvedorEmailService.class);
        service = new EmailServiceImpl(provedor);
    }

    @Test
    void configuradoVemDoProvedor() {
        when(provedor.configurado()).thenReturn(true);
        assertTrue(service.configurado());
    }

    @Test
    void enviadoDevolveTrue() {
        when(provedor.enviar("a@b.com", "A", "T")).thenReturn(ResultadoEnvio.ENVIADO);
        assertTrue(service.enviar("a@b.com", "A", "T"));
    }

    @Test
    void naoConfiguradoOuFalhaDevolveFalseSemPropagar() {
        when(provedor.enviar("a@b.com", "A", "T")).thenReturn(new ResultadoEnvio(Situacao.NAO_CONFIGURADO, null));
        assertFalse(service.enviar("a@b.com", "A", "T"));
        when(provedor.enviar("a@b.com", "A", "T")).thenReturn(new ResultadoEnvio(Situacao.FALHA_TEMPORARIA, "MailSendException"));
        assertFalse(service.enviar("a@b.com", "A", "T"));
    }
}
