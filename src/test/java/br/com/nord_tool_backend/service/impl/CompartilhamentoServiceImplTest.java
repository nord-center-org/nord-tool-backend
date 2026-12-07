package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.AcessoArquivoDto;
import br.com.nord_tool_backend.dto.AlvosCompartilhamentoDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.ArquivoCompartilhamentoForm;
import br.com.nord_tool_backend.repository.BlocoNotasRepository;
import br.com.nord_tool_backend.repository.CompartilhamentoRepository;
import br.com.nord_tool_backend.repository.CronogramaEquipeRepository;
import br.com.nord_tool_backend.repository.CronogramaSemanalRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CompartilhamentoServiceImplTest {

    private static final Long DONO = 9L;
    private static final Long OUTRO = 7L;
    private static final Long CADERNO = 5L;

    private CompartilhamentoRepository repository;
    private BlocoNotasRepository cadernos;
    private br.com.nord_tool_backend.repository.BlocoArquivoRepository arquivos;
    private CronogramaSemanalRepository pessoas;
    private CronogramaEquipeRepository equipes;
    private AutorizacaoService autorizacao;
    private CompartilhamentoServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(CompartilhamentoRepository.class);
        cadernos = mock(BlocoNotasRepository.class);
        pessoas = mock(CronogramaSemanalRepository.class);
        equipes = mock(CronogramaEquipeRepository.class);
        autorizacao = mock(AutorizacaoService.class);
        arquivos = mock(br.com.nord_tool_backend.repository.BlocoArquivoRepository.class);
        service = new CompartilhamentoServiceImpl(repository, cadernos, arquivos, pessoas, equipes, autorizacao);
        when(cadernos.donoDoCaderno(CADERNO)).thenReturn(Optional.of(DONO));
        when(repository.nomeDoUsuario(DONO)).thenReturn(Optional.of("Bento Vilar"));
        when(repository.listar("CADERNO", CADERNO)).thenReturn(Collections.emptyList());
        logado(DONO, Acao.ESCRITA);
    }

    private void logado(Long id, Acao nivel) {
        Map<Modulo, Acao> permissoes = new EnumMap<>(Modulo.class);
        permissoes.put(Modulo.BLOCO_NOTAS, nivel);
        UsuarioAutenticado u = new UsuarioAutenticado(id, "u" + id + "@obra.com", "USUARIO", permissoes, 0, Instant.now());
        when(autorizacao.exigir(eq(Modulo.BLOCO_NOTAS), any(Acao.class))).thenReturn(u);
    }

    private static ArquivoCompartilhamentoForm form(String alcance, Long alvo, String nivel) {
        ArquivoCompartilhamentoForm f = new ArquivoCompartilhamentoForm();
        f.setCdAlcance(alcance);
        f.setIdAlvo(alvo);
        f.setCdNivel(nivel);
        return f;
    }

    @Test
    void donoCompartilhaComUmaPessoaEGravaOHistorico() {
        when(repository.nomeDoAlvo("USUARIO", 12L)).thenReturn(Optional.of("Nicolas"));
        when(repository.nivelDoAlvo("CADERNO", CADERNO, "USUARIO", 12L)).thenReturn(Optional.empty());
        AcessoArquivoDto painel = service.definir("caderno", CADERNO, form("usuario", 12L, "ver"));
        verify(repository).definir("CADERNO", CADERNO, "USUARIO", 12L, "VER", DONO);
        verify(repository).registrarHistorico("CADERNO", CADERNO, "USUARIO", 12L, "Nicolas", null, "VER", DONO);
        assertEquals("DONO", painel.getCdMeuNivel());
        assertEquals("Bento Vilar", painel.getNmDono());
    }

    @Test
    void mudarDeVerParaEditarRegistraOsDoisNiveis() {
        when(repository.nomeDoAlvo("USUARIO", 12L)).thenReturn(Optional.of("Nicolas"));
        when(repository.nivelDoAlvo("CADERNO", CADERNO, "USUARIO", 12L)).thenReturn(Optional.of("VER"));
        service.definir("CADERNO", CADERNO, form("USUARIO", 12L, "EDITAR"));
        verify(repository).registrarHistorico("CADERNO", CADERNO, "USUARIO", 12L, "Nicolas", "VER", "EDITAR", DONO);
    }

    @Test
    void mesmoNivelNaoGravaDeNovo() {
        when(repository.nomeDoAlvo("USUARIO", 12L)).thenReturn(Optional.of("Nicolas"));
        when(repository.nivelDoAlvo("CADERNO", CADERNO, "USUARIO", 12L)).thenReturn(Optional.of("VER"));
        service.definir("CADERNO", CADERNO, form("USUARIO", 12L, "VER"));
        verify(repository, never()).definir(anyString(), any(), anyString(), any(), anyString(), any());
    }

    @Test
    void quemTemAcessoMasNaoEDonoNaoCompartilha() {
        logado(OUTRO, Acao.ESCRITA);
        when(repository.nivel("CADERNO", CADERNO, OUTRO)).thenReturn(Optional.of("EDITAR"));
        assertThrows(AcessoNegadoException.class, () -> service.definir("CADERNO", CADERNO, form("USUARIO", 12L, "VER")));
    }

    @Test
    void quemNaoTemAcessoRecebeNaoEncontrado() {
        logado(OUTRO, Acao.ESCRITA);
        when(repository.nivel("CADERNO", CADERNO, OUTRO)).thenReturn(Optional.empty());
        assertThrows(NaoEncontradoException.class, () -> service.acessos("CADERNO", CADERNO));
        assertThrows(NaoEncontradoException.class, () -> service.definir("CADERNO", CADERNO, form("USUARIO", 12L, "VER")));
    }

    @Test
    void quemRecebeuVeQuemTemAcessoComOProprioNivel() {
        logado(OUTRO, Acao.LEITURA);
        when(repository.nivel("CADERNO", CADERNO, OUTRO)).thenReturn(Optional.of("VER"));
        assertEquals("VER", service.acessos("CADERNO", CADERNO).getCdMeuNivel());
    }

    @Test
    void naoCompartilhaComigoMesmoNemComNivelOuAlcanceInvalido() {
        assertThrows(EntradaInvalidaException.class, () -> service.definir("CADERNO", CADERNO, form("USUARIO", DONO, "VER")));
        assertThrows(EntradaInvalidaException.class, () -> service.definir("CADERNO", CADERNO, form("USUARIO", 12L, "ADMIN")));
        assertThrows(EntradaInvalidaException.class, () -> service.definir("CADERNO", CADERNO, form("EMPRESA", 12L, "VER")));
        assertThrows(EntradaInvalidaException.class, () -> service.definir("PLANILHA", CADERNO, form("USUARIO", 12L, "VER")));
    }

    @Test
    void pessoaInexistenteOuInativaNaoRecebe() {
        when(repository.nomeDoAlvo("USUARIO", 12L)).thenReturn(Optional.empty());
        assertThrows(EntradaInvalidaException.class, () -> service.definir("CADERNO", CADERNO, form("USUARIO", 12L, "VER")));
    }

    @Test
    void obraSoAsDeQuemCompartilha() {
        when(repository.obrasDoUsuario(DONO)).thenReturn(Collections.emptyList());
        assertThrows(EntradaInvalidaException.class, () -> service.definir("CADERNO", CADERNO, form("OBRA", 3L, "VER")));
        AlvosCompartilhamentoDto.ObraAlvoDto obra = new AlvosCompartilhamentoDto.ObraAlvoDto();
        obra.setId(3L);
        when(repository.obrasDoUsuario(DONO)).thenReturn(Collections.singletonList(obra));
        when(repository.nomeDoAlvo("OBRA", 3L)).thenReturn(Optional.of("Avaliação Técnica"));
        service.definir("CADERNO", CADERNO, form("OBRA", 3L, "VER"));
        verify(repository).definir("CADERNO", CADERNO, "OBRA", 3L, "VER", DONO);
    }

    @Test
    void equipeSoAsDeQuemCompartilha() {
        when(equipes.listar(isNull(), eq(DONO), eq(false))).thenReturn(Collections.emptyList());
        assertThrows(EntradaInvalidaException.class, () -> service.definir("CADERNO", CADERNO, form("EQUIPE", 4L, "EDITAR")));
    }

    @Test
    void donoTiraOAcessoEOHistoricoGuardaQueFicouSem() {
        when(repository.nivelDoAlvo("CADERNO", CADERNO, "USUARIO", 12L)).thenReturn(Optional.of("EDITAR"));
        when(repository.nomeDoAlvo("USUARIO", 12L)).thenReturn(Optional.of("Nicolas"));
        service.remover("CADERNO", CADERNO, "USUARIO", 12L);
        verify(repository).remover("CADERNO", CADERNO, "USUARIO", 12L);
        verify(repository).registrarHistorico("CADERNO", CADERNO, "USUARIO", 12L, "Nicolas", "EDITAR", null, DONO);
    }

    @Test
    void administradorTiraOAcessoMasNaoPassaAVerOArquivo() {
        logado(OUTRO, Acao.ADMIN);
        when(repository.nivel("CADERNO", CADERNO, OUTRO)).thenReturn(Optional.empty());
        when(repository.nivelDoAlvo("CADERNO", CADERNO, "USUARIO", 12L)).thenReturn(Optional.of("VER"));
        AcessoArquivoDto r = service.remover("CADERNO", CADERNO, "USUARIO", 12L);
        verify(repository).remover("CADERNO", CADERNO, "USUARIO", 12L);
        assertNull(r.getItens());
        assertThrows(NaoEncontradoException.class, () -> service.acessos("CADERNO", CADERNO));
    }

    @Test
    void historicoSoDonoOuAdministrador() {
        logado(OUTRO, Acao.ESCRITA);
        when(repository.nivel("CADERNO", CADERNO, OUTRO)).thenReturn(Optional.of("EDITAR"));
        assertThrows(AcessoNegadoException.class, () -> service.historico("CADERNO", CADERNO));
        logado(DONO, Acao.ESCRITA);
        service.historico("CADERNO", CADERNO);
        verify(repository).historico("CADERNO", CADERNO);
    }

    @Test
    void cadernoQueNaoExisteEhNaoEncontrado() {
        when(cadernos.donoDoCaderno(99L)).thenReturn(Optional.empty());
        assertThrows(NaoEncontradoException.class, () -> service.acessos("CADERNO", 99L));
    }

    // ---------- v2: planilhas e documentos ----------

    @Test
    void donoCompartilhaUmDocumentoDoBloco() {
        when(arquivos.dono(40L)).thenReturn(Optional.of(DONO));
        when(repository.nomeDoAlvo("USUARIO", OUTRO)).thenReturn(Optional.of("Nicolas"));
        when(repository.nivelDoAlvo("ARQUIVO_BLOCO", 40L, "USUARIO", OUTRO)).thenReturn(Optional.empty());
        service.definir("arquivo_bloco", 40L, form("USUARIO", OUTRO, "EDITAR"));
        verify(repository).definir("ARQUIVO_BLOCO", 40L, "USUARIO", OUTRO, "EDITAR", DONO);
        verify(repository).registrarHistorico("ARQUIVO_BLOCO", 40L, "USUARIO", OUTRO, "Nicolas", null, "EDITAR", DONO);
    }

    @Test
    void documentoQueNaoExisteEhNaoEncontrado() {
        when(arquivos.dono(41L)).thenReturn(Optional.empty());
        assertThrows(NaoEncontradoException.class, () -> service.acessos("ARQUIVO_BLOCO", 41L));
    }
}
