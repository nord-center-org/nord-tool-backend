package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.AcademicoAvaliacaoDto;
import br.com.nord_tool_backend.dto.AcademicoCursoDto;
import br.com.nord_tool_backend.dto.AcademicoMateriaDto;
import br.com.nord_tool_backend.dto.AcademicoMaterialDto;
import br.com.nord_tool_backend.dto.BlocoArquivoDto;
import br.com.nord_tool_backend.dto.BlocoCadernoDto;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.AcademicoAvaliacaoForm;
import br.com.nord_tool_backend.form.AcademicoCursoForm;
import br.com.nord_tool_backend.form.AcademicoMateriaForm;
import br.com.nord_tool_backend.form.AcademicoMaterialForm;
import br.com.nord_tool_backend.form.BlocoArquivoForm;
import br.com.nord_tool_backend.form.BlocoCadernoForm;
import br.com.nord_tool_backend.repository.AcademicoRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.BlocoArquivoService;
import br.com.nord_tool_backend.service.BlocoNotasService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AcademicoServiceImplTest {

    private static final Long EU = 7L;
    private static final LocalDate DIA = LocalDate.of(2026, 12, 10);

    private AcademicoRepository repository;
    private AutorizacaoService autorizacao;
    private BlocoNotasService cadernos;
    private BlocoArquivoService arquivos;
    private AcademicoServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(AcademicoRepository.class);
        autorizacao = mock(AutorizacaoService.class);
        cadernos = mock(BlocoNotasService.class);
        arquivos = mock(BlocoArquivoService.class);
        UsuarioAutenticado u = mock(UsuarioAutenticado.class);
        when(u.getId()).thenReturn(EU);
        when(autorizacao.exigir(any(Modulo.class), any(Acao.class))).thenReturn(u);
        service = new AcademicoServiceImpl(repository, autorizacao, cadernos, arquivos);
    }

    private static AcademicoMateriaForm materia(String nome, Integer semestre) {
        AcademicoMateriaForm m = new AcademicoMateriaForm();
        m.setNmMateria(nome);
        m.setNrSemestre(semestre);
        return m;
    }

    private static AcademicoMateriaDto materiaDto(Long id, Long idCurso, String nome) {
        AcademicoMateriaDto m = new AcademicoMateriaDto();
        m.setId(id);
        m.setIdCurso(idCurso);
        m.setNmMateria(nome);
        m.setNrOrdem(1);
        return m;
    }

    private static AcademicoCursoDto cursoDto(Long id) {
        AcademicoCursoDto c = new AcademicoCursoDto();
        c.setId(id);
        c.setNmCurso("Engenharia Civil");
        return c;
    }

    private static AcademicoAvaliacaoForm avaliacao(Long idMateria) {
        AcademicoAvaliacaoForm f = new AcademicoAvaliacaoForm();
        f.setIdMateria(idMateria);
        f.setCdTipo("PROVA");
        f.setNmTitulo("  P1 ");
        f.setDtAvaliacao(DIA);
        f.setNmHorario("19:00");
        return f;
    }

    private static AcademicoAvaliacaoDto avaliacaoDto(Long id, Long idCronograma) {
        AcademicoAvaliacaoDto a = new AcademicoAvaliacaoDto();
        a.setId(id);
        a.setIdCronogramaSemanal(idCronograma);
        return a;
    }

    @Test
    void criarCursoComGradeAbreUmCadernoPorMateria() {
        when(repository.inserirCurso(eq(EU), any())).thenReturn(10L);
        when(repository.inserirMateria(eq(10L), any(), anyInt())).thenReturn(100L, 101L);
        BlocoCadernoDto caderno = new BlocoCadernoDto();
        caderno.setId(500L);
        when(cadernos.criar(any())).thenReturn(caderno);
        when(repository.buscarCurso(EU, 10L)).thenReturn(Optional.of(cursoDto(10L)));
        when(repository.listarMaterias(10L)).thenReturn(List.of(materiaDto(100L, 10L, "Cálculo I"), materiaDto(101L, 10L, "Física I")));
        AcademicoCursoForm f = new AcademicoCursoForm();
        f.setNmCurso("  Engenharia Civil ");
        f.setNmInstituicao("   ");
        f.setMaterias(new ArrayList<>(List.of(materia(" Cálculo I ", 1), materia("Física I", 1))));
        f.setCriarCadernos(true);

        AcademicoCursoDto c = service.criarCurso(f);

        assertEquals(2L, c.getQtMaterias());
        assertEquals("Engenharia Civil", f.getNmCurso());
        assertNull(f.getNmInstituicao());
        verify(repository).inserirMateria(eq(10L), any(), eq(1));
        verify(repository).inserirMateria(eq(10L), any(), eq(2));
        ArgumentCaptor<BlocoCadernoForm> nome = ArgumentCaptor.forClass(BlocoCadernoForm.class);
        verify(cadernos, times(2)).criar(nome.capture());
        assertEquals("Cálculo I", nome.getAllValues().get(0).getNmTitulo());
        verify(repository).ligarCaderno(EU, 500L, 100L);
        verify(repository).ligarCaderno(EU, 500L, 101L);
        verify(autorizacao).exigir(Modulo.ACADEMICO, Acao.ESCRITA);
    }

    @Test
    void criarCursoSemCadernosNaoMexeNoBloco() {
        when(repository.inserirCurso(eq(EU), any())).thenReturn(10L);
        when(repository.buscarCurso(EU, 10L)).thenReturn(Optional.of(cursoDto(10L)));
        AcademicoCursoForm f = new AcademicoCursoForm();
        f.setNmCurso("Direito");
        f.setMaterias(new ArrayList<>(List.of(materia("Civil I", 1))));
        service.criarCurso(f);
        verify(cadernos, never()).criar(any());
    }

    @Test
    void limiteDeCursos() {
        when(repository.contarCursos(EU)).thenReturn((long) AcademicoServiceImpl.MAX_CURSOS);
        AcademicoCursoForm f = new AcademicoCursoForm();
        f.setNmCurso("Mais um");
        assertThrows(NegocioException.class, () -> service.criarCurso(f));
        verify(repository, never()).inserirCurso(any(), any());
    }

    @Test
    void cursoDeOutraPessoaNaoAparece() {
        when(repository.buscarCurso(EU, 99L)).thenReturn(Optional.empty());
        assertThrows(NaoEncontradoException.class, () -> service.curso(99L));
        assertThrows(NaoEncontradoException.class, () -> service.excluirCurso(99L));
        verify(repository, never()).excluirCurso(any(), any());
    }

    @Test
    void excluirCursoTiraAsProvasDoCronograma() {
        when(repository.buscarCurso(EU, 10L)).thenReturn(Optional.of(cursoDto(10L)));
        when(repository.cronogramaDoCurso(10L)).thenReturn(List.of(70L, 71L));
        service.excluirCurso(10L);
        verify(repository).excluirCronograma(EU, 70L);
        verify(repository).excluirCronograma(EU, 71L);
        verify(repository).excluirCurso(EU, 10L);
    }

    @Test
    void materialPlanilhaCriaNoBlocoELigaAMateria() {
        when(repository.buscarMateria(EU, 100L)).thenReturn(Optional.of(materiaDto(100L, 10L, "Cálculo I")));
        BlocoArquivoDto a = new BlocoArquivoDto();
        a.setId(300L);
        a.setNmTitulo("Notas");
        when(arquivos.criar(any())).thenReturn(a);
        AcademicoMaterialForm f = new AcademicoMaterialForm();
        f.setCdTipo("PLANILHA");
        f.setNmTitulo(" Notas ");

        AcademicoMaterialDto m = service.criarMaterial(100L, f);

        assertEquals("PLANILHA", m.getCdTipo());
        assertEquals(300L, m.getId());
        ArgumentCaptor<BlocoArquivoForm> form = ArgumentCaptor.forClass(BlocoArquivoForm.class);
        verify(arquivos).criar(form.capture());
        assertEquals("PLANILHA", form.getValue().getCdTipo());
        assertEquals("Notas", form.getValue().getNmTitulo());
        verify(repository).ligarArquivo(EU, 300L, 100L);
        verify(cadernos, never()).criar(any());
    }

    @Test
    void avaliacaoNovaVaiParaOCronograma() {
        when(repository.buscarMateria(EU, 100L)).thenReturn(Optional.of(materiaDto(100L, 10L, "Cálculo I")));
        when(repository.inserirCronograma(eq(EU), anyString(), any(), any(), any(), eq(DIA))).thenReturn(70L);
        when(repository.inserirAvaliacao(any(), eq(70L))).thenReturn(5L);
        when(repository.listarAvaliacoes(EU, null, 5L)).thenReturn(List.of(avaliacaoDto(5L, 70L)));

        AcademicoAvaliacaoDto a = service.criarAvaliacao(avaliacao(100L));

        assertEquals(70L, a.getIdCronogramaSemanal());
        verify(repository).inserirCronograma(EU, "Prova: Cálculo I — P1", "19:00", null, "Cálculo I", DIA);
    }

    @Test
    void avaliacaoForaDoCronograma() {
        when(repository.buscarMateria(EU, 100L)).thenReturn(Optional.of(materiaDto(100L, 10L, "Cálculo I")));
        when(repository.inserirAvaliacao(any(), isNull())).thenReturn(5L);
        when(repository.listarAvaliacoes(EU, null, 5L)).thenReturn(List.of(avaliacaoDto(5L, null)));
        AcademicoAvaliacaoForm f = avaliacao(100L);
        f.setInCronograma(false);
        service.criarAvaliacao(f);
        verify(repository, never()).inserirCronograma(any(), any(), any(), any(), any(), any());
    }

    @Test
    void alterarAvaliacaoAtualizaOuRecriaOItemDoCronograma() {
        when(repository.buscarMateria(EU, 100L)).thenReturn(Optional.of(materiaDto(100L, 10L, "Cálculo I")));
        when(repository.listarAvaliacoes(EU, null, 5L)).thenReturn(List.of(avaliacaoDto(5L, 70L)));
        // o item foi apagado lá no cronograma: recria
        when(repository.alterarCronograma(eq(EU), eq(70L), anyString(), any(), any(), any(), eq(DIA))).thenReturn(0);
        when(repository.inserirCronograma(eq(EU), anyString(), any(), any(), any(), eq(DIA))).thenReturn(71L);
        service.alterarAvaliacao(5L, avaliacao(100L));
        verify(repository).alterarAvaliacao(eq(5L), any(), eq(71L));

        // tirar do cronograma apaga o item
        AcademicoAvaliacaoForm f = avaliacao(100L);
        f.setInCronograma(false);
        service.alterarAvaliacao(5L, f);
        verify(repository).excluirCronograma(EU, 70L);
        verify(repository).alterarAvaliacao(eq(5L), any(), isNull());
    }

    @Test
    void excluirAvaliacaoTiraDoCronograma() {
        when(repository.listarAvaliacoes(EU, null, 5L)).thenReturn(List.of(avaliacaoDto(5L, 70L)));
        service.excluirAvaliacao(5L);
        verify(repository).excluirCronograma(EU, 70L);
        verify(repository).excluirAvaliacao(5L);
    }

    @Test
    void nomeLongoNoCronogramaECortado() {
        String longo = "x".repeat(150);
        when(repository.buscarMateria(EU, 100L)).thenReturn(Optional.of(materiaDto(100L, 10L, longo)));
        when(repository.inserirCronograma(eq(EU), anyString(), any(), any(), any(), eq(DIA))).thenReturn(70L);
        when(repository.inserirAvaliacao(any(), eq(70L))).thenReturn(5L);
        when(repository.listarAvaliacoes(EU, null, 5L)).thenReturn(List.of(avaliacaoDto(5L, 70L)));
        AcademicoAvaliacaoForm f = avaliacao(100L);
        f.setNmTitulo("y".repeat(120));
        service.criarAvaliacao(f);
        ArgumentCaptor<String> nome = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> tag = ArgumentCaptor.forClass(String.class);
        verify(repository).inserirCronograma(eq(EU), nome.capture(), any(), any(), tag.capture(), eq(DIA));
        assertEquals(200, nome.getValue().length());
        assertEquals(60, tag.getValue().length());
    }
}
