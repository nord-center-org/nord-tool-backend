package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.FvDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.FvConfigForm;
import br.com.nord_tool_backend.form.FvIniciosForm;
import br.com.nord_tool_backend.repository.FvRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.ContextoFaseService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FvServiceImplTest {

    private FvRepository repository;
    private AutorizacaoService autorizacao;
    private FvServiceImpl service;
    private final LocalDateTime agora = LocalDateTime.of(2026, 12, 3, 10, 30);

    @BeforeEach
    void preparar() {
        repository = mock(FvRepository.class);
        autorizacao = mock(AutorizacaoService.class);
        ContextoFaseService contexto = mock(ContextoFaseService.class);
        service = new FvServiceImpl(repository, autorizacao, contexto, Clock.fixed(Instant.parse("2026-12-03T13:30:00Z"), ZoneOffset.UTC));
        when(contexto.obraEscolhida()).thenReturn(7L);
        when(repository.torreDaObra(7L, 1L)).thenReturn(true);
    }

    private static UsuarioAutenticado usuario(Map<Modulo, Acao> acessos) {
        return new UsuarioAutenticado(3L, "a@obra.com", "USUARIO", acessos, 0, Instant.now());
    }

    private static FvIniciosForm.Item item(Long torre, String pav, String ciclo) {
        FvIniciosForm.Item i = new FvIniciosForm.Item();
        i.setIdTorre(torre);
        i.setPavimento(pav);
        i.setCiclo(ciclo);
        return i;
    }

    @Test
    void inicioNovoCriaPendenciasEInicioRepetidoNao() {
        when(autorizacao.exigirAutenticado()).thenReturn(usuario(Collections.singletonMap(Modulo.ESCADINHA, Acao.ESCRITA)));
        when(repository.registrarInicio(7L, 1L, "p1", "c1", 3L, agora)).thenReturn(2);
        when(repository.registrarInicio(7L, 1L, "p2", "c1", 3L, agora)).thenReturn(-1);
        FvIniciosForm f = new FvIniciosForm();
        f.setInicios(List.of(item(1L, "p1", "c1"), item(1L, "p1", "c1"), item(1L, "p2", "c1")));
        FvDto.Inicios r = service.registrarInicios(f);
        assertEquals(1, r.getNovos());
        assertEquals(2, r.getPendencias());
        verify(repository, times(1)).registrarInicio(7L, 1L, "p1", "c1", 3L, agora);
        verify(autorizacao, never()).exigir(any(), any());
    }

    @Test
    void inicioExigeAcessoAEscadinhaOuFvsETorreDaObra() {
        when(autorizacao.exigirAutenticado()).thenReturn(usuario(Collections.emptyMap()));
        when(autorizacao.exigir(Modulo.FVS, Acao.LEITURA)).thenThrow(new AcessoNegadoException("sem acesso"));
        FvIniciosForm f = new FvIniciosForm();
        f.setInicios(List.of(item(1L, "p1", "c1")));
        assertThrows(AcessoNegadoException.class, () -> service.registrarInicios(f));
        when(autorizacao.exigirAutenticado()).thenReturn(usuario(Collections.singletonMap(Modulo.FVS, Acao.LEITURA)));
        f.setInicios(List.of(item(99L, "p1", "c1")));
        assertThrows(NaoEncontradoException.class, () -> service.registrarInicios(f));
        verify(repository, never()).registrarInicio(anyLong(), anyLong(), anyString(), anyString(), anyLong(), any());
    }

    @Test
    void configuracaoLimpaRepetidosEVaziosESubstituiALista() {
        when(autorizacao.exigir(Modulo.FVS, Acao.ESCRITA)).thenReturn(usuario(Collections.singletonMap(Modulo.FVS, Acao.ESCRITA)));
        FvConfigForm f = new FvConfigForm();
        f.setFvs(Arrays.asList(" FV-01  Armação ", "fv-01 armação", "", null, "FV-02 Fôrma"));
        FvDto.ConfigCiclo c = service.configurar("c1", f);
        assertEquals(List.of("FV-01 Armação", "FV-02 Fôrma"), c.getFvs());
        verify(repository).substituirConfig(7L, "c1", List.of("FV-01 Armação", "FV-02 Fôrma"), 3L, agora);
        assertThrows(EntradaInvalidaException.class, () -> service.configurar("c 1", f));
    }

    @Test
    void statusSegueOLink() {
        assertEquals("PENDENTE_CRIAR", FvServiceImpl.status(null, null));
        assertEquals("PENDENTE_CRIAR", FvServiceImpl.status("APROVADA", null));
        assertEquals("CANCELADA", FvServiceImpl.status("cancelada", null));
        assertEquals("ABERTA", FvServiceImpl.status("PENDENTE_CRIAR", "https://snag/fv/1"));
        assertEquals("APROVADA", FvServiceImpl.status("aprovada", "https://snag/fv/1"));
        assertThrows(EntradaInvalidaException.class, () -> FvServiceImpl.status("OK", null));
        assertThrows(EntradaInvalidaException.class, () -> FvServiceImpl.link("snag.com/fv/1"));
        assertEquals("https://app.snag/fv/1", FvServiceImpl.link("  https://app.snag/fv/1 "));
    }
}
