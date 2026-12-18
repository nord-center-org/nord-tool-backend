package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.repository.EmailFilaRepository;
import br.com.nord_tool_backend.service.CifraParametrosService;
import br.com.nord_tool_backend.service.ModeloEmailService.Modelo;
import br.com.nord_tool_backend.service.ProvedorEmailService;
import br.com.nord_tool_backend.service.ProvedorEmailService.ResultadoEnvio;
import br.com.nord_tool_backend.service.ProvedorEmailService.Situacao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmailServiceImplTest {

    private ProvedorEmailService provedor;
    private EmailFilaRepository fila;
    private CifraParametrosService cifra;
    private EmailServiceImpl service;

    @BeforeEach
    void setUp() {
        provedor = mock(ProvedorEmailService.class);
        fila = mock(EmailFilaRepository.class);
        cifra = mock(CifraParametrosService.class);
        service = new EmailServiceImpl(provedor, fila, cifra, new ModeloEmailServiceImpl("https://app.nord"), JsonMapper.builder().build(),
                Clock.fixed(Instant.parse("2026-12-18T15:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void configuradoVemDoProvedor() {
        when(provedor.configurado()).thenReturn(true);
        assertTrue(service.configurado());
    }

    @Test
    void enviarRenderizaOModeloEMandaHtmlETexto() {
        when(provedor.enviar(eq("a@b.com"), eq("NordTool — cadastro aprovado"), contains("Ana"), contains("cid:logo")))
                .thenReturn(ResultadoEnvio.ENVIADO);
        assertTrue(service.enviar("a@b.com", Modelo.CADASTRO_APROVADO, Map.of("nome", "Ana")));
    }

    @Test
    void naoConfiguradoOuFalhaDevolveFalseSemPropagar() {
        when(provedor.enviar(anyString(), anyString(), anyString(), anyString())).thenReturn(new ResultadoEnvio(Situacao.NAO_CONFIGURADO, null));
        assertFalse(service.enviar("a@b.com", Modelo.CONTA_EXCLUIDA, Map.of()));
        when(provedor.enviar(anyString(), anyString(), anyString(), anyString())).thenReturn(new ResultadoEnvio(Situacao.FALHA_TEMPORARIA, "X"));
        assertFalse(service.enviar("a@b.com", Modelo.CONTA_EXCLUIDA, Map.of()));
    }

    @Test
    void enfileirarGravaOsParametrosCifradosENaoChamaOProvedor() {
        when(cifra.cifrar("{\"nome\":\"Ana\"}")).thenReturn("cifrado");
        service.enfileirar("a@b.com", Modelo.CADASTRO_APROVADO, Map.of("nome", "Ana"));
        verify(fila).enfileirar("a@b.com", "CADASTRO_APROVADO", "cifrado", LocalDateTime.of(2026, 12, 18, 15, 0));
        verify(provedor, never()).enviar(anyString(), anyString(), anyString(), any());
    }

    @Test
    void enfileirarComParametroErradoFalhaNaHoraSemGravar() {
        assertThrows(IllegalArgumentException.class, () -> service.enfileirar("a@b.com", Modelo.CADASTRO_APROVADO, Map.of()));
        service.enfileirar("a@b.com", Modelo.CONTA_EXCLUIDA, null);
        verify(fila, never()).enfileirar(eq("a@b.com"), eq("CADASTRO_APROVADO"), any(), any());
        verify(cifra).cifrar("{}");
    }
}
