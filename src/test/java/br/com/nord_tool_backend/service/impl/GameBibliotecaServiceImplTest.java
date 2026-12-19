package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.GameCartuchoDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.repository.GameBibliotecaRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GameBibliotecaServiceImplTest {
    private static final Long DONO = 7L;
    private static final Long OUTRO = 8L;
    private final UUID id = UUID.fromString("12345678-1234-4234-9234-123456789abc");
    private final GameBibliotecaRepository repositorio = mock(GameBibliotecaRepository.class);
    private final AutorizacaoService autorizacao = mock(AutorizacaoService.class);
    private final GameBibliotecaServiceImpl servico = new GameBibliotecaServiceImpl(repositorio, autorizacao);
    private final GameCartuchoDto item = new GameCartuchoDto(id, "teste.sfc", 32768, "x", Instant.EPOCH, 0);

    private static UsuarioAutenticado usuario(Long dono) {
        return new UsuarioAutenticado(dono, "fixture@example.invalid", "USUARIO", Map.of(), 1, Instant.EPOCH);
    }

    @BeforeEach
    void preparar() {
        when(autorizacao.exigir(Modulo.GAMES_EMULACAO, Acao.LEITURA)).thenReturn(usuario(DONO));
        when(autorizacao.exigir(Modulo.GAMES, Acao.ADMIN)).thenReturn(usuario(DONO));
    }

    @Test
    void contasDiferentesComLeituraVeemOMesmoCatalogo() {
        byte[] bin = cartucho(0);
        when(repositorio.listar()).thenReturn(List.of(item));
        when(repositorio.abrir(id)).thenReturn(Optional.of(bin));
        assertEquals(List.of(item), servico.listar());
        assertArrayEquals(bin, servico.abrir(id));
        when(autorizacao.exigir(Modulo.GAMES_EMULACAO, Acao.LEITURA)).thenReturn(usuario(OUTRO));
        assertEquals(List.of(item), servico.listar());
        assertArrayEquals(bin, servico.abrir(id));
        verify(repositorio, times(2)).abrir(id);
    }

    @Test
    void semAcessoDeLeituraNaoPodeBaixarMesmoComId() {
        when(autorizacao.exigir(Modulo.GAMES_EMULACAO, Acao.LEITURA)).thenThrow(new AcessoNegadoException("Sem acesso."));
        assertThrows(AcessoNegadoException.class, servico::listar);
        assertThrows(AcessoNegadoException.class, () -> servico.abrir(id));
        verifyNoInteractions(repositorio);
    }

    @Test
    void semLiberacaoDeEmulacaoNaoListaNemBaixaNemVeCapaMesmoComGames() {
        when(autorizacao.exigir(Modulo.GAMES, Acao.LEITURA)).thenReturn(usuario(DONO));
        when(autorizacao.exigir(Modulo.GAMES_EMULACAO, Acao.LEITURA)).thenThrow(new AcessoNegadoException("Sem acesso."));
        assertThrows(AcessoNegadoException.class, servico::listar);
        assertThrows(AcessoNegadoException.class, () -> servico.abrir(id));
        assertThrows(AcessoNegadoException.class, () -> servico.capa(id));
        verifyNoInteractions(repositorio);
    }

    @Test
    void jogadorNaoPodePublicarOuRetirar() {
        when(autorizacao.exigir(Modulo.GAMES, Acao.ADMIN)).thenThrow(new AcessoNegadoException("Sem acesso."));
        assertThrows(AcessoNegadoException.class, () -> servico.salvar("jogo.sfc", cartucho(0), true));
        assertThrows(AcessoNegadoException.class, () -> servico.remover(id));
        verifyNoInteractions(repositorio);
    }

    @Test
    void somenteAdminRenomeiaSemAlterarConteudo() {
        GameCartuchoDto atualizado = new GameCartuchoDto(id, "Aventura Dourada.sfc", 32768, "x", Instant.EPOCH, 0);
        when(repositorio.renomear(id, "Aventura Dourada")).thenReturn(Optional.of(atualizado));
        assertEquals(atualizado, servico.renomear(id, " Aventura Dourada.smc "));
        verify(repositorio).renomear(id, "Aventura Dourada");
        assertThrows(EntradaInvalidaException.class, () -> servico.renomear(id, "../jogo"));
        assertThrows(EntradaInvalidaException.class, () -> servico.renomear(id, " "));
        assertThrows(NaoEncontradoException.class, () -> servico.renomear(UUID.randomUUID(), "Outro"));
        when(autorizacao.exigir(Modulo.GAMES, Acao.ADMIN)).thenThrow(new AcessoNegadoException("Sem acesso."));
        assertThrows(AcessoNegadoException.class, () -> servico.renomear(id, "Negado"));
        verify(repositorio, never()).renomear(id, "Negado");
    }

    @Test
    void exigeConfirmacaoAntesDaPublicacao() {
        assertThrows(EntradaInvalidaException.class, () -> servico.salvar("jogo.sfc", cartucho(0), false));
        verifyNoInteractions(repositorio);
    }

    @Test
    void adminPodeRetirarEIdAusenteNaoAbre() {
        when(repositorio.remover(id)).thenReturn(true, false);
        assertDoesNotThrow(() -> servico.remover(id));
        assertThrows(NaoEncontradoException.class, () -> servico.remover(id));
        assertThrows(NaoEncontradoException.class, () -> servico.abrir(id));
    }

    @Test
    void publicacaoDoMesmoCartuchoNaoDuplicaNoCatalogo() {
        byte[] bin = cartucho(512);
        when(repositorio.buscarPorHash(anyString())).thenReturn(Optional.empty(), Optional.of(item));
        when(repositorio.usoCatalogo()).thenReturn(new long[] {0, 0});
        when(repositorio.inserir(eq(DONO), eq("Teste.SMC"), same(bin), matches("[0-9a-f]{64}"))).thenReturn(item);
        assertEquals(item, servico.salvar(" Teste.SMC ", bin, true));
        when(autorizacao.exigir(Modulo.GAMES, Acao.ADMIN)).thenReturn(usuario(OUTRO));
        assertEquals(item, servico.salvar(" Outro.SMC ", bin, true));
        verify(repositorio, times(1)).inserir(eq(DONO), eq("Teste.SMC"), same(bin), anyString());
        verify(repositorio, times(2)).serializarEscritas();
    }

    @Test
    void rejeitaIsoNomeComCaminhoArquivoMalformadoOuCartuchoMuitoGrande() {
        assertThrows(EntradaInvalidaException.class, () -> servico.salvar("jogo.iso", cartucho(0), true));
        assertThrows(EntradaInvalidaException.class, () -> servico.salvar("../jogo.sfc", cartucho(0), true));
        assertThrows(EntradaInvalidaException.class, () -> servico.salvar("jogo.sfc", new byte[32769], true));
        assertThrows(EntradaInvalidaException.class, () -> servico.salvar("jogo.sfc", new byte[32768], true));
        assertThrows(EntradaInvalidaException.class, () -> servico.salvar("jogo.sfc", new byte[8389121], true));
        verifyNoInteractions(repositorio);
    }

    @Test
    void travaAoAtingirLimiteDoCatalogo() {
        when(repositorio.buscarPorHash(anyString())).thenReturn(Optional.empty());
        byte[] bin = cartucho(0);
        when(repositorio.usoCatalogo()).thenReturn(new long[] {20, 0}, new long[] {0, 64L * 1024 * 1024});
        for (int i = 0; i < 2; i++) {
            assertThrows(EntradaInvalidaException.class, () -> servico.salvar("jogo.sfc", bin, true));
        }
        verify(repositorio, never()).inserir(anyLong(), anyString(), any(), anyString());
    }

    @Test
    void capaCompartilhadaSoAdminAlteraELeituraTemAcesso() throws IOException {
        byte[] jpg = criarJpg(170, 220);
        GameCartuchoDto atualizado = new GameCartuchoDto(id, "teste.sfc", 32768, "x", Instant.EPOCH, 1);
        when(repositorio.trocarCapa(eq(id), any(byte[].class))).thenReturn(Optional.of(atualizado));
        when(repositorio.capa(id)).thenReturn(Optional.of(jpg));
        assertEquals(atualizado, servico.trocarCapa(id, jpg));
        assertArrayEquals(jpg, servico.capa(id));
        when(autorizacao.exigir(Modulo.GAMES, Acao.ADMIN)).thenThrow(new AcessoNegadoException("Sem acesso."));
        assertThrows(AcessoNegadoException.class, () -> servico.trocarCapa(id, jpg));
        when(autorizacao.exigir(Modulo.GAMES_EMULACAO, Acao.LEITURA)).thenThrow(new AcessoNegadoException("Sem acesso."));
        assertThrows(AcessoNegadoException.class, () -> servico.capa(id));
        verify(repositorio).trocarCapa(eq(id), any(byte[].class));
        verify(repositorio).capa(id);
    }

    @Test
    void rejeitaCapaInvalidaOuComDimensoesExcessivas() throws IOException {
        for (byte[] invalida : new byte[][] {null, {1, 2, 3}, {(byte) 0xff, (byte) 0xd8, (byte) 0xff}, criarJpg(513, 16)}) {
            assertThrows(EntradaInvalidaException.class, () -> servico.trocarCapa(id, invalida));
        }
        verifyNoInteractions(repositorio);
    }

    @Test
    void capaOuJogoAusentesNaoSaoInventados() throws IOException {
        byte[] jpg = criarJpg(3, 3);
        assertThrows(NaoEncontradoException.class, () -> servico.capa(id));
        assertThrows(NaoEncontradoException.class, () -> servico.trocarCapa(id, jpg));
    }

    private static byte[] criarJpg(int largura, int altura) throws IOException {
        BufferedImage imagem = new BufferedImage(largura, altura, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(imagem, "JPEG", out);
        return out.toByteArray();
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
