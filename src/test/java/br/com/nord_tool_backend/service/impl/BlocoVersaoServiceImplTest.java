package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.BlocoArquivoDto;
import br.com.nord_tool_backend.dto.BlocoCadernoDto;
import br.com.nord_tool_backend.dto.BlocoDocumentoDto;
import br.com.nord_tool_backend.dto.BlocoVersaoDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.BlocoArquivoForm;
import br.com.nord_tool_backend.form.BlocoDocumentoForm;
import br.com.nord_tool_backend.repository.BlocoVersaoRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.BlocoArquivoService;
import br.com.nord_tool_backend.service.BlocoNotasService;
import br.com.nord_tool_backend.service.BlocoVersaoGuardaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BlocoVersaoServiceImplTest {

    private BlocoVersaoRepository repository;
    private BlocoVersaoGuardaService guarda;
    private BlocoArquivoService arquivos;
    private BlocoNotasService cadernos;
    private BlocoVersaoServiceImpl service;
    private final UsuarioAutenticado eu = new UsuarioAutenticado(7L, "eu@obra.com", "USUARIO", Collections.emptyMap(), 0, Instant.now());

    @BeforeEach
    void setUp() {
        repository = mock(BlocoVersaoRepository.class);
        guarda = mock(BlocoVersaoGuardaService.class);
        arquivos = mock(BlocoArquivoService.class);
        cadernos = mock(BlocoNotasService.class);
        AutorizacaoService autorizacao = mock(AutorizacaoService.class);
        when(autorizacao.exigir(Modulo.BLOCO_NOTAS, Acao.ESCRITA)).thenReturn(eu);
        service = new BlocoVersaoServiceImpl(repository, guarda, arquivos, cadernos, autorizacao);
    }

    private void documentoAvulso(String nivel) {
        BlocoArquivoDto a = new BlocoArquivoDto();
        a.setConteudo("<p>curto</p>");
        a.setNrVersao(8);
        a.setCdNivel(nivel);
        when(arquivos.abrir(5L)).thenReturn(a);
    }

    private BlocoVersaoDto versao(String recurso, Long id) {
        BlocoVersaoDto v = new BlocoVersaoDto();
        v.setId(70L);
        v.setCdRecurso(recurso);
        v.setIdRecurso(id);
        v.setNrVersao(6);
        v.setConteudo("<p>longo, com tudo</p>");
        when(repository.buscar(70L)).thenReturn(Optional.of(v));
        return v;
    }

    @Test
    void listaAsVersoesDeQuemPodeVer() {
        documentoAvulso("VER");
        BlocoVersaoDto v = new BlocoVersaoDto();
        when(repository.listar("ARQUIVO_BLOCO", 5L)).thenReturn(List.of(v));
        assertEquals(List.of(v), service.listar("arquivo_bloco", 5L));
        verify(arquivos).abrir(5L);
    }

    @Test
    void recursoOuIdInvalido() {
        assertThrows(EntradaInvalidaException.class, () -> service.listar("MAPA", 5L));
        assertThrows(EntradaInvalidaException.class, () -> service.listar(null, 5L));
        assertThrows(EntradaInvalidaException.class, () -> service.listar("ARQUIVO_BLOCO", null));
    }

    @Test
    void semAcessoAoArquivoNaoVeAsVersoes() {
        when(arquivos.abrir(5L)).thenThrow(new NaoEncontradoException("Arquivo não encontrado"));
        assertThrows(NaoEncontradoException.class, () -> service.listar("ARQUIVO_BLOCO", 5L));
        versao("ARQUIVO_BLOCO", 5L);
        assertThrows(NaoEncontradoException.class, () -> service.abrir(70L));
        when(repository.buscar(71L)).thenReturn(Optional.empty());
        assertThrows(NaoEncontradoException.class, () -> service.abrir(71L));
    }

    @Test
    void abreUmaVersaoComOConteudo() {
        documentoAvulso("VER");
        versao("ARQUIVO_BLOCO", 5L);
        assertEquals("<p>longo, com tudo</p>", service.abrir(70L).getConteudo());
    }

    @Test
    void restaurarGuardaAAtualESalvaAAntiga() {
        documentoAvulso("EDITAR");
        versao("ARQUIVO_BLOCO", 5L);
        BlocoArquivoDto salvo = new BlocoArquivoDto();
        salvo.setNrVersao(9);
        when(arquivos.salvar(eq(5L), any(BlocoArquivoForm.class))).thenReturn(salvo);
        assertEquals(9, service.restaurar(70L, 8));
        verify(guarda).guardar("ARQUIVO_BLOCO", 5L, 8, "<p>curto</p>", eu, BlocoVersaoServiceImpl.MANTER);
        ArgumentCaptor<BlocoArquivoForm> f = ArgumentCaptor.forClass(BlocoArquivoForm.class);
        verify(arquivos).salvar(eq(5L), f.capture());
        assertEquals("<p>longo, com tudo</p>", f.getValue().getConteudo());
        assertEquals(8, f.getValue().getNrVersao());
    }

    @Test
    void restaurarNoDocumentoDoCaderno() {
        BlocoCadernoDto c = new BlocoCadernoDto();
        c.setCdNivel("DONO");
        BlocoDocumentoDto d = new BlocoDocumentoDto();
        d.setHtml("<p>curto</p>");
        d.setNrVersao(3);
        when(cadernos.abrir(4L)).thenReturn(c);
        when(cadernos.documento(4L)).thenReturn(d);
        versao("DOCUMENTO_CADERNO", 4L);
        BlocoDocumentoDto novo = new BlocoDocumentoDto();
        novo.setNrVersao(4);
        when(cadernos.salvarDocumento(eq(4L), any(BlocoDocumentoForm.class))).thenReturn(novo);
        assertEquals(4, service.restaurar(70L, 3));
        verify(guarda).guardar("DOCUMENTO_CADERNO", 4L, 3, "<p>curto</p>", eu, BlocoVersaoServiceImpl.MANTER);
        ArgumentCaptor<BlocoDocumentoForm> f = ArgumentCaptor.forClass(BlocoDocumentoForm.class);
        verify(cadernos).salvarDocumento(eq(4L), f.capture());
        assertEquals("<p>longo, com tudo</p>", f.getValue().getHtml());
    }

    @Test
    void quemSoVeNaoRestauraEVersaoVelhaDaConflito() {
        documentoAvulso("VER");
        versao("ARQUIVO_BLOCO", 5L);
        assertThrows(AcessoNegadoException.class, () -> service.restaurar(70L, 8));
        documentoAvulso("DONO");
        assertThrows(ConflitoException.class, () -> service.restaurar(70L, 7));
        assertThrows(EntradaInvalidaException.class, () -> service.restaurar(70L, null));
        verify(guarda, never()).guardar(any(), any(), anyInt(), any(), any(), anyInt());
    }
}
