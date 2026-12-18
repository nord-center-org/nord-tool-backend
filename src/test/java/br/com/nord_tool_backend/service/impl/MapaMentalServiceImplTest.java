package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.MapaMentalDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.MapaMentalForm;
import br.com.nord_tool_backend.repository.MapaMentalRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MapaMentalServiceImplTest {

    private static final Long EU = 7L;
    private static final String JSON = "{\"layout\":\"arvore\",\"raiz\":{\"id\":\"raiz\",\"texto\":\"Obra\",\"filhos\":[]}}";

    private MapaMentalRepository repository;
    private AutorizacaoService autorizacao;
    private MapaMentalServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(MapaMentalRepository.class);
        autorizacao = mock(AutorizacaoService.class);
        UsuarioAutenticado u = mock(UsuarioAutenticado.class);
        when(u.getId()).thenReturn(EU);
        when(autorizacao.exigir(any(Modulo.class), any(Acao.class))).thenReturn(u);
        service = new MapaMentalServiceImpl(repository, autorizacao, new JsonMapper());
    }

    private static MapaMentalDto mapa(Long id, String tipo, Long dono) {
        MapaMentalDto m = new MapaMentalDto();
        m.setId(id);
        m.setCdTipo(tipo);
        m.setIdDono(dono);
        m.setNmTitulo("Mapa");
        m.setNrVersao(3);
        m.setTxConteudo(JSON);
        return m;
    }

    private static MapaMentalForm form(String tipo, String titulo, String conteudo, Integer versao) {
        MapaMentalForm f = new MapaMentalForm();
        f.setCdTipo(tipo);
        f.setNmTitulo(titulo);
        f.setTxConteudo(conteudo);
        f.setNrVersao(versao);
        return f;
    }

    @Test
    void listarUsaOModuloDoTipo() {
        service.listar(null);
        verify(autorizacao).exigir(Modulo.MAPAS_MENTAIS, Acao.LEITURA);
        verify(repository).listar("LIVRE", EU);
        service.listar("FLUXO");
        verify(autorizacao).exigir(Modulo.FLUXO_ATIVIDADES, Acao.LEITURA);
        assertThrows(EntradaInvalidaException.class, () -> service.listar("OUTRO"));
    }

    @Test
    void criarSemConteudoComecaComONoCentral() {
        when(repository.inserir(eq(EU), eq("LIVRE"), eq("Estudos"), anyString())).thenReturn(5L);
        when(repository.buscar(5L)).thenReturn(Optional.of(mapa(5L, "LIVRE", EU)));
        service.criar(form(null, "  Estudos ", null, null));
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(repository).inserir(eq(EU), eq("LIVRE"), eq("Estudos"), json.capture());
        assertTrue(json.getValue().contains("\"raiz\":{\"id\":\"raiz\",\"texto\":\"Estudos\""), json.getValue());
        verify(autorizacao).exigir(Modulo.MAPAS_MENTAIS, Acao.ESCRITA);
    }

    @Test
    void conteudoInvalidoOuGrandeDemaisERecusado() {
        assertThrows(EntradaInvalidaException.class, () -> service.criar(form("LIVRE", "x", "[1,2]", null)));
        assertThrows(EntradaInvalidaException.class, () -> service.criar(form("LIVRE", "x", "{\"raiz\":1}", null)));
        assertThrows(EntradaInvalidaException.class, () -> service.criar(form("LIVRE", "x", "{quebrado", null)));
        String grande = "{\"raiz\":{},\"x\":\"" + "a".repeat(MapaMentalServiceImpl.MAX_CONTEUDO) + "\"}";
        assertThrows(EntradaInvalidaException.class, () -> service.criar(form("LIVRE", "x", grande, null)));
        assertThrows(EntradaInvalidaException.class, () -> service.criar(form("LIVRE", "   ", null, null)));
        verify(repository, never()).inserir(any(), any(), any(), any());
    }

    @Test
    void limiteDeMapas() {
        when(repository.contar(EU)).thenReturn((long) MapaMentalServiceImpl.MAX_MAPAS);
        assertThrows(NegocioException.class, () -> service.criar(form("FLUXO", "Esteira", null, null)));
    }

    @Test
    void mapaLivreDeOutraPessoaNaoAparece() {
        when(repository.buscar(9L)).thenReturn(Optional.of(mapa(9L, "LIVRE", 99L)));
        assertThrows(NaoEncontradoException.class, () -> service.abrir(9L));
        assertThrows(NaoEncontradoException.class, () -> service.salvar(9L, form(null, "x", JSON, 3)));
    }

    @Test
    void fluxoDaEquipeAbreParaQuemTemOAcesso() {
        when(repository.buscar(9L)).thenReturn(Optional.of(mapa(9L, "FLUXO", 99L)));
        assertEquals(JSON, service.abrir(9L).getTxConteudo());
        verify(autorizacao).exigir(Modulo.FLUXO_ATIVIDADES, Acao.LEITURA);
    }

    @Test
    void salvarComVersaoVelhaDaConflito() {
        when(repository.buscar(5L)).thenReturn(Optional.of(mapa(5L, "LIVRE", EU)));
        when(repository.alterar(5L, EU, "Novo", JSON, 2)).thenReturn(0);
        assertThrows(ConflitoException.class, () -> service.salvar(5L, form(null, "Novo", JSON, 2)));
        assertThrows(EntradaInvalidaException.class, () -> service.salvar(5L, form(null, "Novo", JSON, null)));
    }

    @Test
    void salvarDevolveSemConteudo() {
        when(repository.buscar(5L)).thenReturn(Optional.of(mapa(5L, "LIVRE", EU)));
        when(repository.alterar(5L, EU, "Mapa", null, 3)).thenReturn(1);
        assertNull(service.salvar(5L, form(null, null, null, 3)).getTxConteudo());
    }

    @Test
    void excluirFluxoDeOutraPessoaExigeAdmin() {
        when(repository.buscar(9L)).thenReturn(Optional.of(mapa(9L, "FLUXO", 99L)));
        when(autorizacao.exigir(Modulo.FLUXO_ATIVIDADES, Acao.ADMIN)).thenThrow(new AcessoNegadoException("Sem acesso"));
        assertThrows(AcessoNegadoException.class, () -> service.excluir(9L));
        verify(repository, never()).excluir(any());

        when(repository.buscar(10L)).thenReturn(Optional.of(mapa(10L, "FLUXO", EU)));
        service.excluir(10L);
        verify(repository).excluir(10L);
    }

    private static final String FLUXO_JSON = "{\"layout\":\"arvore\",\"raiz\":{\"id\":\"raiz\",\"texto\":\"Liberação\",\"filhos\":["
            + "{\"id\":\"a\",\"texto\":\"Vistoria\",\"responsavel\":\"Ana\",\"prazo\":\"2026-12-10\",\"status\":\"fazendo\",\"filhos\":[]},"
            + "{\"id\":\"b\",\"texto\":\"Sem prazo\",\"filhos\":[{\"id\":\"c\",\"texto\":\"Entrega\",\"prazo\":\"2026-12-20\",\"status\":\"feito\",\"filhos\":[]}]},"
            + "{\"id\":\"d\",\"texto\":\"Data ruim\",\"prazo\":\"amanhã\",\"filhos\":[]}]}}";

    @Test
    @SuppressWarnings("unchecked")
    void etapasComPrazoDoFluxoVaoParaOCronogramaDoDono() {
        MapaMentalDto atual = mapa(5L, "FLUXO", 99L);
        atual.setTxConteudo(FLUXO_JSON);
        when(repository.buscar(5L)).thenReturn(Optional.of(atual));
        when(repository.alterar(eq(5L), eq(EU), anyString(), anyString(), eq(3))).thenReturn(1);
        when(repository.ligacoesCronograma(5L)).thenReturn(Map.of("c", 40L, "sumiu", 41L));
        when(repository.inserirItemCronograma(eq(99L), any())).thenReturn(50L);

        service.salvar(5L, form(null, "Liberação", FLUXO_JSON, 3));

        ArgumentCaptor<MapaMentalRepository.EtapaCronograma> nova = ArgumentCaptor.forClass(MapaMentalRepository.EtapaCronograma.class);
        verify(repository).inserirItemCronograma(eq(99L), nova.capture());
        assertEquals("a", nova.getValue().cdNo());
        assertEquals("Vistoria", nova.getValue().nome());
        assertEquals(LocalDate.of(2026, 12, 10), nova.getValue().prazo());
        assertEquals("executar", nova.getValue().status());
        assertTrue(nova.getValue().observacao().contains("Responsável: Ana"));
        assertEquals("Fluxo: Liberação", nova.getValue().tag());
        verify(repository).ligarCronograma(5L, "a", 50L);

        ArgumentCaptor<MapaMentalRepository.EtapaCronograma> alterada = ArgumentCaptor.forClass(MapaMentalRepository.EtapaCronograma.class);
        verify(repository).alterarItemCronograma(eq(40L), alterada.capture());
        assertEquals("finalizada", alterada.getValue().status());

        ArgumentCaptor<java.util.Collection<Long>> apagados = ArgumentCaptor.forClass(java.util.Collection.class);
        verify(repository).excluirItensCronograma(apagados.capture());
        assertEquals(List.of(41L), List.copyOf(apagados.getValue()));
    }

    @Test
    void mapaLivreNaoMexeNoCronograma() {
        when(repository.buscar(5L)).thenReturn(Optional.of(mapa(5L, "LIVRE", EU)));
        when(repository.alterar(eq(5L), eq(EU), anyString(), anyString(), eq(3))).thenReturn(1);
        service.salvar(5L, form(null, "Mapa", FLUXO_JSON, 3));
        verify(repository, never()).ligacoesCronograma(any());
        verify(repository, never()).inserirItemCronograma(any(), any());
    }

    @Test
    void excluirFluxoTiraAsEtapasDoCronograma() {
        when(repository.buscar(5L)).thenReturn(Optional.of(mapa(5L, "FLUXO", EU)));
        when(repository.ligacoesCronograma(5L)).thenReturn(Map.of("a", 40L));
        service.excluir(5L);
        verify(repository, times(1)).excluirItensCronograma(org.mockito.ArgumentMatchers.argThat(c -> List.copyOf(c).equals(List.of(40L))));
        verify(repository).excluir(5L);
    }
}
