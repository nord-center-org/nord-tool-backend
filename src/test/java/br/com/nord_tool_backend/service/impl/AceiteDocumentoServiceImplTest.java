package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.DocumentoVersaoDto;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.FalhaInternaException;
import br.com.nord_tool_backend.form.AceiteDocumentoForm;
import br.com.nord_tool_backend.repository.AceiteDocumentoRepository;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AceiteDocumentoServiceImplTest {

    private AceiteDocumentoRepository repository;
    private AutorizacaoService autorizacao;
    private AceiteDocumentoServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(AceiteDocumentoRepository.class);
        autorizacao = mock(AutorizacaoService.class);
        service = new AceiteDocumentoServiceImpl(repository, autorizacao);
        Map<String, Integer> vigentes = new LinkedHashMap<>();
        vigentes.put("TERMOS_USO", 2);
        vigentes.put("PRIVACIDADE", 1);
        vigentes.put("TERMOS_ASSINATURA", 1);
        when(repository.versoesVigentes()).thenReturn(vigentes);
    }

    private static AceiteDocumentoForm form(String documento, int versao) {
        AceiteDocumentoForm f = new AceiteDocumentoForm();
        f.setDocumento(documento);
        f.setVersao(versao);
        return f;
    }

    private void logado() {
        when(autorizacao.exigirAutenticado()).thenReturn(new UsuarioAutenticado(5L, "a@b.com", "BASICO", Map.of(), 0, Instant.now()));
    }

    @Test
    void vigentesDevolveTodosOsTextosEmOrdem() {
        assertEquals(List.of(new DocumentoVersaoDto("PRIVACIDADE", 1), new DocumentoVersaoDto("TERMOS_ASSINATURA", 1),
                new DocumentoVersaoDto("TERMOS_USO", 2)), service.vigentes());
    }

    @Test
    void cadastroSemVersoesNaoConfereNemGrava() {
        service.conferirCadastro(null, null);
        service.registrarCadastro(9L, null, null);
        verifyNoInteractions(repository);
    }

    @Test
    void cadastroComSoUmaVersaoERecusado() {
        assertThrows(EntradaInvalidaException.class, () -> service.conferirCadastro(1, null));
        assertThrows(EntradaInvalidaException.class, () -> service.conferirCadastro(null, 2));
    }

    @Test
    void cadastroComVersoesVigentesPassaEGravaOsDoisAceites() {
        service.conferirCadastro(1, 2);
        service.registrarCadastro(9L, 1, 2);
        verify(repository).registrar(9L, "PRIVACIDADE", 1);
        verify(repository).registrar(9L, "TERMOS_USO", 2);
    }

    @Test
    void cadastroComVersaoAntigaRecusaComVersaoDesatualizadaEDizAVersaoNova() {
        ConflitoException e = assertThrows(ConflitoException.class, () -> service.conferirCadastro(1, 1));
        assertEquals("VERSAO_DESATUALIZADA", e.getCdErro());
        assertTrue(e.getMessage().contains("Termos de Uso") && e.getMessage().contains("versão 2"));
        verify(repository, never()).registrar(any(), any(), anyInt());
    }

    @Test
    void textoSemVersaoPublicadaEFalhaInterna() {
        when(repository.versoesVigentes()).thenReturn(Map.of("TERMOS_USO", 1));
        assertThrows(FalhaInternaException.class, () -> service.conferirCadastro(1, 1));
    }

    @Test
    void aceitarGravaAVersaoVigenteDoUsuarioLogado() {
        logado();
        assertEquals(AceiteDocumentoServiceImpl.MSG_ACEITE, service.aceitar(form(" termos_uso ", 2)).getTxMensagem());
        verify(repository).registrar(5L, "TERMOS_USO", 2);
    }

    @Test
    void aceitarVersaoAntigaOuDocumentoDesconhecidoNaoGrava() {
        logado();
        ConflitoException e = assertThrows(ConflitoException.class, () -> service.aceitar(form("TERMOS_ASSINATURA", 0)));
        assertTrue(e.getMessage().contains("Termos da Assinatura"));
        assertThrows(ConflitoException.class, () -> service.aceitar(form("PRIVACIDADE", 2)));
        assertThrows(EntradaInvalidaException.class, () -> service.aceitar(form("OUTRO", 1)));
        verify(repository, never()).registrar(any(), any(), anyInt());
    }

    @Test
    void pendentesListaOsExigidosComVersaoNovaNaoAceita() {
        when(repository.versoesAceitas(5L)).thenReturn(Map.of("PRIVACIDADE", 1, "TERMOS_USO", 1));
        assertEquals(List.of("TERMOS_USO"), service.pendentes(5L));
        when(repository.versoesAceitas(5L)).thenReturn(Map.of());
        assertEquals(List.of("PRIVACIDADE", "TERMOS_USO"), service.pendentes(5L));
        when(repository.versoesAceitas(5L)).thenReturn(Map.of("PRIVACIDADE", 1, "TERMOS_USO", 2));
        assertEquals(List.of(), service.pendentes(5L));
    }

    @Test
    void pendentesIgnoraTextoAindaNaoPublicado() {
        when(repository.versoesVigentes()).thenReturn(Map.of("PRIVACIDADE", 1));
        when(repository.versoesAceitas(5L)).thenReturn(Map.of("PRIVACIDADE", 1));
        assertEquals(List.of(), service.pendentes(5L));
    }
}
