package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.DiarioObraDto;
import br.com.nord_tool_backend.dto.DiarioObraFotoDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.DiarioObraForm;
import br.com.nord_tool_backend.repository.DiarioObraRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.ContextoFaseService;
import br.com.nord_tool_backend.storage.ArmazenamentoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DiarioObraServiceImplTest {

    private static final Long OBRA = 3L;
    private static final Long EU = 7L;
    /** 2026-12-03 01:00 UTC = 2026-12-02 22:00 em São Paulo. */
    private static final Clock RELOGIO = Clock.fixed(Instant.parse("2026-12-03T01:00:00Z"), ZoneOffset.UTC);
    private static final byte[] PDF = "%PDF-1.7 teste".getBytes(StandardCharsets.US_ASCII);

    private DiarioObraRepository repository;
    private AutorizacaoService autorizacao;
    private ArmazenamentoService armazenamento;
    private DiarioObraServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(DiarioObraRepository.class);
        autorizacao = mock(AutorizacaoService.class);
        armazenamento = mock(ArmazenamentoService.class);
        ContextoFaseService contexto = mock(ContextoFaseService.class);
        when(contexto.obraEscolhida()).thenReturn(OBRA);
        UsuarioAutenticado u = mock(UsuarioAutenticado.class);
        when(u.getId()).thenReturn(EU);
        when(autorizacao.exigir(any(Modulo.class), any(Acao.class))).thenReturn(u);
        service = new DiarioObraServiceImpl(repository, autorizacao, contexto, armazenamento, RELOGIO);
    }

    private static DiarioObraDto dia(Long id, String status, int fotos, Long criador) {
        DiarioObraDto d = new DiarioObraDto();
        d.setId(id);
        d.setIdObra(OBRA);
        d.setCdStatus(status);
        d.setQtFotos(fotos);
        d.setIdUsuarioCriacao(criador);
        return d;
    }

    @Test
    void semDataAbreOHojeDeSaoPauloEReaproveitaODiaExistente() {
        when(repository.doDia(OBRA, LocalDate.of(2026, 12, 2))).thenReturn(Optional.of(10L));
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "ABERTO", 0, EU)));
        assertEquals(10L, service.abrirDia(new DiarioObraForm()).getId());
        verify(repository, never()).inserir(any(), any(), any(), any());
    }

    @Test
    void diaFuturoERecusado() {
        DiarioObraForm f = new DiarioObraForm();
        f.setDtDia(LocalDate.of(2026, 12, 3));
        assertThrows(EntradaInvalidaException.class, () -> service.abrirDia(f));
    }

    @Test
    void criaODiaQuandoNaoExiste() {
        when(repository.doDia(eq(OBRA), any())).thenReturn(Optional.empty());
        when(repository.inserir(OBRA, LocalDate.of(2026, 12, 1), null, EU)).thenReturn(Optional.of(11L));
        when(repository.buscar(OBRA, 11L)).thenReturn(Optional.of(dia(11L, "ABERTO", 0, EU)));
        DiarioObraForm f = new DiarioObraForm();
        f.setDtDia(LocalDate.of(2026, 12, 1));
        assertEquals(11L, service.abrirDia(f).getId());
    }

    @Test
    void diaDeOutraObraNaoAparece() {
        when(repository.buscar(OBRA, 99L)).thenReturn(Optional.empty());
        assertThrows(NaoEncontradoException.class, () -> service.abrir(99L));
    }

    @Test
    void diaFechadoNaoRecebeFoto() {
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "FECHADO", 2, EU)));
        assertThrows(NegocioException.class, () -> service.adicionarFoto(10L, "a.jpg", new byte[]{1}, null));
        verify(armazenamento, never()).salvar(anyString(), anyString(), any());
    }

    @Test
    void limiteDeFotosPorDia() {
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "ABERTO", DiarioObraServiceImpl.MAX_FOTOS, EU)));
        assertThrows(NegocioException.class, () -> service.adicionarFoto(10L, "a.jpg", new byte[]{1}, null));
    }

    @Test
    void fecharSemFotoERecusado() {
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "ABERTO", 0, EU)));
        assertThrows(NegocioException.class, () -> service.fechar(10L, "dia.pdf", PDF));
    }

    @Test
    void fecharGuardaOPdfEDescartaSeOutraPessoaFechouAntes() {
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "ABERTO", 3, EU)));
        when(armazenamento.salvar(eq("dia.pdf"), anyString(), eq(PDF))).thenReturn(50L);
        when(repository.fechar(10L, 50L, EU)).thenReturn(0);
        assertThrows(ConflitoException.class, () -> service.fechar(10L, "dia.pdf", PDF));
        verify(armazenamento).apagar(50L);
    }

    @Test
    void reabrirExigeAdminEApagaOPdf() {
        DiarioObraDto fechado = dia(10L, "FECHADO", 3, EU);
        fechado.setIdArquivoPdf(50L);
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(fechado));
        service.reabrir(10L);
        verify(autorizacao).exigir(Modulo.DIARIO_OBRA, Acao.ADMIN);
        verify(repository).reabrir(10L);
        verify(armazenamento).apagar(50L);
    }

    @Test
    void apagarDiaDeOutraPessoaExigeAdmin() {
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "ABERTO", 1, 8L)));
        when(autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.ADMIN)).thenThrow(new AcessoNegadoException("sem acesso"));
        assertThrows(AcessoNegadoException.class, () -> service.excluir(10L));
        verify(repository, never()).excluir(any());
    }

    @Test
    void apagarODiaApagaOsArquivosDasFotos() {
        when(repository.buscar(OBRA, 10L)).thenReturn(Optional.of(dia(10L, "ABERTO", 1, EU)));
        DiarioObraFotoDto f = new DiarioObraFotoDto();
        f.setIdArquivo(70L);
        when(repository.fotos(anyList())).thenReturn(List.of(f));
        service.excluir(10L);
        verify(repository).excluir(10L);
        verify(armazenamento).apagar(70L);
    }

    @Test
    void periodoValidaOIntervaloEVemEmOrdemCronologica() {
        assertThrows(EntradaInvalidaException.class, () -> service.periodo(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 1)));
        assertThrows(EntradaInvalidaException.class, () -> service.periodo(LocalDate.of(2025, 1, 1), LocalDate.of(2026, 12, 1)));
        DiarioObraDto novo = dia(2L, "FECHADO", 1, EU);
        DiarioObraDto velho = dia(1L, "FECHADO", 1, EU);
        when(repository.listar(OBRA, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30))).thenReturn(List.of(novo, velho));
        DiarioObraFotoDto f = new DiarioObraFotoDto();
        f.setIdDiario(1L);
        when(repository.fotos(anyList())).thenReturn(List.of(f));
        List<DiarioObraDto> r = service.periodo(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
        assertEquals(List.of(1L, 2L), List.of(r.get(0).getId(), r.get(1).getId()));
        assertEquals(1, r.get(0).getFotos().size());
        assertEquals(0, r.get(1).getFotos().size());
    }
}
