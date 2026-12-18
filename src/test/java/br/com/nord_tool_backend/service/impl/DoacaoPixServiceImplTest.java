package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.DoacaoPixDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.form.DoacaoPixForm;
import br.com.nord_tool_backend.repository.ConfiguracaoSistemaRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Collections;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DoacaoPixServiceImplTest {

    private ConfiguracaoSistemaRepository repository;
    private AutorizacaoService autorizacao;
    private DoacaoPixServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(ConfiguracaoSistemaRepository.class);
        autorizacao = mock(AutorizacaoService.class);
        UsuarioAutenticado adm = new UsuarioAutenticado(1L, "adm@obra.com", "ADMIN", Collections.emptyMap(), 0, Instant.now());
        when(autorizacao.exigirAutenticado()).thenReturn(adm);
        when(autorizacao.exigir(Modulo.ADMINISTRACAO, Acao.ADMIN)).thenReturn(adm);
        service = new DoacaoPixServiceImpl(repository, autorizacao, new JsonMapper());
    }

    private static DoacaoPixForm form(String chave, String nome, String cidade) {
        DoacaoPixForm f = new DoacaoPixForm();
        f.setChave(chave);
        f.setNome(nome);
        f.setCidade(cidade);
        return f;
    }

    @Test
    void semCadastroOuJsonEstragadoVoltaVazio() {
        when(repository.buscar("DOACAO_PIX")).thenReturn(Optional.empty());
        assertFalse(service.buscar().isPresent());
        when(repository.buscar("DOACAO_PIX")).thenReturn(Optional.of("{x"));
        assertFalse(service.buscar().isPresent());
    }

    @Test
    void leOCadastrado() {
        when(repository.buscar("DOACAO_PIX")).thenReturn(Optional.of("{\"chave\":\"a@b.com\",\"nome\":\"Fulano\",\"cidade\":\"Recife\"}"));
        assertEquals(new DoacaoPixDto("a@b.com", "Fulano", "Recife"), service.buscar().orElseThrow());
    }

    @Test
    void normalizaOsTiposDeChave() {
        assertEquals("a@b.com", DoacaoPixServiceImpl.normalizarChave("A@B.com"));
        assertEquals("12345678909", DoacaoPixServiceImpl.normalizarChave("123.456.789-09"));
        assertEquals("12345678000195", DoacaoPixServiceImpl.normalizarChave("12.345.678/0001-95"));
        assertEquals("+5581999998888", DoacaoPixServiceImpl.normalizarChave("+55 (81) 99999-8888"));
        assertEquals("123e4567-e89b-12d3-a456-426614174000", DoacaoPixServiceImpl.normalizarChave("123E4567-E89B-12D3-A456-426614174000"));
        assertThrows(EntradaInvalidaException.class, () -> DoacaoPixServiceImpl.normalizarChave("chave qualquer"));
        assertThrows(EntradaInvalidaException.class, () -> DoacaoPixServiceImpl.normalizarChave("81999998888x"));
    }

    @Test
    void salvaComoJsonComQuemAlterou() {
        DoacaoPixDto pix = service.salvar(form(" 123.456.789-09 ", " Fulano ", "Recife")).orElseThrow();
        assertEquals(new DoacaoPixDto("12345678909", "Fulano", "Recife"), pix);
        verify(repository).salvar(eq("DOACAO_PIX"), eq("{\"chave\":\"12345678909\",\"nome\":\"Fulano\",\"cidade\":\"Recife\"}"), eq(1L));
    }

    @Test
    void chaveVaziaApaga() {
        assertFalse(service.salvar(form("  ", null, null)).isPresent());
        verify(repository).remover("DOACAO_PIX");
        verify(repository, never()).salvar(anyString(), anyString(), anyLong());
    }

    @Test
    void exigeNomeECidade() {
        assertThrows(EntradaInvalidaException.class, () -> service.salvar(form("a@b.com", "", "Recife")));
        assertThrows(EntradaInvalidaException.class, () -> service.salvar(form("a@b.com", "Fulano", "Cidade com nome grande")));
    }

    @Test
    void soAdministradorAltera() {
        when(autorizacao.exigir(Modulo.ADMINISTRACAO, Acao.ADMIN)).thenThrow(new AcessoNegadoException("sem permissão"));
        assertThrows(AcessoNegadoException.class, () -> service.salvar(form("a@b.com", "Fulano", "Recife")));
        verify(repository, never()).salvar(any(), any(), any());
        verify(repository, never()).remover(any());
    }
}
