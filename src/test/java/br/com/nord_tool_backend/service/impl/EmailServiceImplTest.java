package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.repository.EmailFilaRepository;
import br.com.nord_tool_backend.service.CifraParametrosService;
import br.com.nord_tool_backend.service.ProvedorEmailService;
import br.com.nord_tool_backend.service.ProvedorEmailService.ResultadoEnvio;
import br.com.nord_tool_backend.service.ProvedorEmailService.Situacao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

class EmailServiceImplTest {

    private ProvedorEmailService provedor;
    private EmailServiceImpl service;
    private EmailFilaRepository fila;
    private CifraParametrosService cifra;

    @BeforeEach
    void setUp() {
        provedor = mock(ProvedorEmailService.class);
        fila = mock(EmailFilaRepository.class);
        cifra = mock(CifraParametrosService.class);
        service = new EmailServiceImpl(provedor, fila, cifra, Clock.fixed(Instant.parse("2026-12-18T15:00:00Z"), ZoneOffset.UTC));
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

    @Test
    void enfileirarGravaCifradoENaoChamaOProvedor() {
        when(cifra.cifrar("Assunto\u0000Texto com token")).thenReturn("cifrado");
        service.enfileirar("a@b.com", "NOVA_SENHA", "Assunto", "Texto com token");
        verify(fila).enfileirar("a@b.com", "NOVA_SENHA", "cifrado", LocalDateTime.of(2026, 12, 18, 15, 0));
        verify(provedor, never()).enviar(anyString(), anyString(), anyString());
    }
}
