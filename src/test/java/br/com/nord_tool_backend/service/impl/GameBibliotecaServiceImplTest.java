package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.GameCartuchoDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.repository.GameBibliotecaRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GameBibliotecaServiceImplTest {
    private static final Long DONO = 7L;
    private static final Long OUTRO = 8L;
    private final UUID id = UUID.fromString("12345678-1234-4234-9234-123456789abc");
    private final GameBibliotecaRepository repositorio = mock(GameBibliotecaRepository.class);
    private final AutorizacaoService autorizacao = mock(AutorizacaoService.class);
    private final GameBibliotecaServiceImpl servico = new GameBibliotecaServiceImpl(repositorio, autorizacao);
    private final GameCartuchoDto item = new GameCartuchoDto(id, "teste.sfc", 32768, "x", Instant.EPOCH);

    private static UsuarioAutenticado usuario(Long dono) {
        return new UsuarioAutenticado(dono, "fixture@example.invalid", "USUARIO", Map.of(), 1, Instant.EPOCH);
    }

    @BeforeEach
    void preparar() {
        when(autorizacao.exigir(Modulo.GAMES, Acao.LEITURA)).thenReturn(usuario(DONO));
        when(autorizacao.exigir(Modulo.GAMES, Acao.ESCRITA)).thenReturn(usuario(DONO));
    }

    @Test
    void duasSessoesNaMesmaContaLeemOsMesmosDados() {
        byte[] bin = cartucho(0);
        when(repositorio.listar(DONO)).thenReturn(List.of(item));
        when(repositorio.abrir(DONO, id)).thenReturn(Optional.of(bin));
        assertEquals(List.of(item), servico.listar());
        assertArrayEquals(bin, servico.abrir(id));
        when(autorizacao.exigir(Modulo.GAMES, Acao.LEITURA)).thenReturn(usuario(DONO));
        assertArrayEquals(bin, servico.abrir(id));
        verify(repositorio, times(2)).abrir(DONO, id);
    }

    @Test
    void outraContaNaoPodeLerOuExcluirUsandoIdConhecido() {
        when(autorizacao.exigir(Modulo.GAMES, Acao.LEITURA)).thenReturn(usuario(OUTRO));
        when(autorizacao.exigir(Modulo.GAMES, Acao.ESCRITA)).thenReturn(usuario(OUTRO));
        when(repositorio.abrir(OUTRO, id)).thenReturn(Optional.empty());
        assertThrows(NaoEncontradoException.class, () -> servico.abrir(id));
        assertThrows(NaoEncontradoException.class, () -> servico.remover(id));
        verify(repositorio).abrir(OUTRO, id);
        verify(repositorio).remover(OUTRO, id);
        verifyNoMoreInteractions(repositorio);
    }

    @Test
    void donoPodeExcluirASuaCopia() {
        when(repositorio.remover(DONO, id)).thenReturn(true);
        assertDoesNotThrow(() -> servico.remover(id));
    }

    @Test
    void salvaCartuchoComCabecalhoSMCIdempotente() {
        byte[] bin = cartucho(512);
        when(repositorio.buscarPorHash(eq(DONO), anyString())).thenReturn(Optional.empty(), Optional.of(item));
        when(repositorio.usoConta(DONO)).thenReturn(new long[] {0, 0});
        when(repositorio.inserir(eq(DONO), eq("Teste.SMC"), same(bin), matches("[0-9a-f]{64}"))).thenReturn(item);
        assertEquals(item, servico.salvar(" Teste.SMC ", bin));
        assertEquals(item, servico.salvar(" Teste.SMC ", bin));
        verify(repositorio, times(1)).inserir(eq(DONO), eq("Teste.SMC"), same(bin), anyString());
        verify(repositorio, times(2)).serializarEscritas();
    }

    @Test
    void rejeitaIsoNomeComCaminhoArquivoMalformadoOuCartuchoMuitoGrande() {
        assertThrows(EntradaInvalidaException.class, () -> servico.salvar("jogo.iso", cartucho(0)));
        assertThrows(EntradaInvalidaException.class, () -> servico.salvar("../jogo.sfc", cartucho(0)));
        assertThrows(EntradaInvalidaException.class, () -> servico.salvar("jogo.sfc", new byte[32769]));
        assertThrows(EntradaInvalidaException.class, () -> servico.salvar("jogo.sfc", new byte[32768]));
        assertThrows(EntradaInvalidaException.class, () -> servico.salvar("jogo.sfc", new byte[8389121]));
        verifyNoInteractions(repositorio);
    }

    @Test
    void travaAoAtingirLimitePorContaOuPorAmbiente() {
        when(repositorio.buscarPorHash(eq(DONO), anyString())).thenReturn(Optional.empty());
        byte[] bin = cartucho(0);
        when(repositorio.usoConta(DONO)).thenReturn(new long[] {20, 0}, new long[] {0, 64L * 1024 * 1024}, new long[] {1, 32768});
        when(repositorio.usoAmbiente()).thenReturn(256L * 1024 * 1024);
        for (int i = 0; i < 3; i++) {
            assertThrows(EntradaInvalidaException.class, () -> servico.salvar("jogo.sfc", bin));
        }
        verify(repositorio, never()).inserir(anyLong(), anyString(), any(), anyString());
    }

    private static byte[] cartucho(int prefixo) {
        byte[] bytes = new byte[32768 + prefixo];
        int i = 0x7fc0 + prefixo;
        bytes[i + 0x15] = 0x20;
        bytes[i + 0x17] = 5;
        bytes[i + 0x3d] = (byte) 0x80;
        return bytes;
    }
}
