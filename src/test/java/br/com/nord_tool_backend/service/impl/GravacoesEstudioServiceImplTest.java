package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.GravacoesEstudioService.Video;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GravacoesEstudioServiceImplTest {
    private static final long DONO = 7L;
    private static final String ID = "video-teste";
    private static final String WEBM = "video/webm";
    private static final String CHAVE = " WHERE id_usuario=? AND cd_gravacao=?";
    private static final long DATA = 1700000000000L;
    private static final byte[] CABECALHO = {0x1a, 0x45, (byte) 0xdf, (byte) 0xa3};
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AutorizacaoService auth = mock(AutorizacaoService.class);
    private final GravacoesEstudioServiceImpl service = new GravacoesEstudioServiceImpl(jdbc, auth);

    @BeforeEach
    void configurar() {
        UsuarioAutenticado u = mock(UsuarioAutenticado.class);
        when(u.getId()).thenReturn(DONO);
        when(auth.exigir(Modulo.REPERTORIO, Acao.LEITURA)).thenReturn(u);
        when(auth.exigir(Modulo.REPERTORIO, Acao.ESCRITA)).thenReturn(u);
    }

    @Test
    void listaSoProntasDoDono() {
        Video v = video(1, true);
        when(jdbc.query(contains("id_usuario=? AND fl_pronto"), any(RowMapper.class), eq(DONO))).thenReturn(List.of(v));
        assertEquals(List.of(v), service.listar());
        verify(auth).exigir(Modulo.REPERTORIO, Acao.LEITURA);
    }

    @Test
    void reservaERespeitaCota() {
        when(jdbc.query(contains("FOR UPDATE"), any(RowMapper.class), eq(DONO), eq(ID))).thenReturn(List.of());
        when(jdbc.queryForObject(contains("WHERE id_usuario=?"), eq(Long.class), eq(DONO))).thenReturn(0L, 2L * 1024 * 1024 * 1024);
        when(jdbc.queryForObject(contains("sum(nr_bytes)"), eq(Long.class))).thenReturn(0L);
        when(jdbc.queryForObject(contains("count(*)"), eq(Integer.class), eq(DONO))).thenReturn(0);
        assertEquals(0, iniciar(4).getPartes());
        verify(jdbc).update(startsWith("INSERT INTO estudio_gravacao "), eq(DONO), eq(ID), eq("Leitura"), eq("estudio"), eq(WEBM), eq(4), eq(DATA), eq(3d));
        assertThrows(EntradaInvalidaException.class, () -> iniciar(4));
    }

    @Test
    void retomaReservaCompativelSemDuplicar() {
        Video v = video(0, false);
        quandoEncontrar(v);
        assertSame(v, iniciar(4));
        assertThrows(EntradaInvalidaException.class, () -> iniciar(8));
    }

    @Test
    void recusaMetadadosInvalidosAntesDoBanco() {
        assertThrows(EntradaInvalidaException.class, () -> iniciar(0));
        assertThrows(EntradaInvalidaException.class, () -> service.iniciar(ID, "Teste", "outro", WEBM, 4, DATA, null));
        assertThrows(NaoEncontradoException.class, () -> service.iniciar("../x", "Teste", "estudio", WEBM, 4, DATA, null));
        verifyNoInteractions(jdbc);
    }

    @Test
    void validaOrdemTamanhoECabecalhoAntesDePublicar() {
        quandoEncontrar(video(0, false));
        assertThrows(EntradaInvalidaException.class, () -> service.enviar(ID, 1, CABECALHO));
        assertThrows(EntradaInvalidaException.class, () -> service.enviar(ID, 0, new byte[4]));
        service.enviar(ID, 0, CABECALHO);
        verify(jdbc).update(startsWith("INSERT INTO estudio_gravacao_parte"), eq(DONO), eq(ID), eq(0), eq(CABECALHO));
        verify(jdbc).update("UPDATE estudio_gravacao SET nr_partes=?,fl_pronto=?,dh_atualizacao=now()" + CHAVE, 1, true, DONO, ID);
    }

    @Test
    void parteRepetidaDeveTerOsMesmosBytes() {
        quandoEncontrar(video(1, true));
        parte();
        service.enviar(ID, 0, CABECALHO);
        assertThrows(EntradaInvalidaException.class, () -> service.enviar(ID, 0, new byte[4]));
    }

    @Test
    void baixaSoParteProntaERestritaAoDono() {
        quandoEncontrar(video(0, false), video(1, true));
        parte();
        assertThrows(NaoEncontradoException.class, () -> service.baixar(ID, 0));
        assertThrows(NaoEncontradoException.class, () -> service.baixar(ID, -1));
        assertArrayEquals(CABECALHO, service.baixar(ID, 0));
        verify(auth, org.mockito.Mockito.times(3)).exigir(Modulo.REPERTORIO, Acao.LEITURA);
    }

    @Test
    void trataAusenciaOuOutroDonoEApagaApenasDoDonoAtual() {
        when(jdbc.query(startsWith("SELECT cd_gravacao"), any(RowMapper.class), eq(DONO), eq(ID))).thenReturn(List.of());
        assertThrows(NaoEncontradoException.class, () -> service.baixar(ID, 0));
        when(jdbc.update("DELETE FROM estudio_gravacao" + CHAVE, DONO, ID)).thenReturn(0, 1);
        assertThrows(NaoEncontradoException.class, () -> service.apagar(ID));
        service.apagar(ID);
    }

    @Test
    void reconheceWebmEMp4() {
        assertTrue(GravacoesEstudioServiceImpl.cabecalho(WEBM, CABECALHO));
        assertFalse(GravacoesEstudioServiceImpl.cabecalho(WEBM, new byte[2]));
        assertTrue(GravacoesEstudioServiceImpl.cabecalho("video/mp4",
                new byte[]{0, 0, 0, 20, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm'}));
        assertFalse(GravacoesEstudioServiceImpl.cabecalho("video/mp4", CABECALHO));
    }

    private Video iniciar(int tamanho) { return service.iniciar(ID, "Leitura", "estudio", WEBM, tamanho, DATA, 3d); }

    private void quandoEncontrar(Video v, Video... seguintes) {
        var resultado = when(jdbc.query(startsWith("SELECT cd_gravacao"), any(RowMapper.class), eq(DONO), eq(ID))).thenReturn(List.of(v));
        for (Video seguinte : seguintes) resultado.thenReturn(List.of(seguinte));
    }

    private void parte() {
        when(jdbc.query(startsWith("SELECT arquivo"), any(RowMapper.class), eq(DONO), eq(ID), eq(0))).thenReturn(List.of(CABECALHO));
    }

    private static Video video(int partes, boolean pronto) { return new Video(ID, "Leitura", "estudio", WEBM, 4, DATA, 3d, partes, pronto); }
}
