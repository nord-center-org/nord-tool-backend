package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.AcademicoAvaliacaoDto;
import br.com.nord_tool_backend.dto.AcademicoCursoDto;
import br.com.nord_tool_backend.dto.AcademicoMateriaDto;
import br.com.nord_tool_backend.form.AcademicoAvaliacaoForm;
import br.com.nord_tool_backend.form.AcademicoCursoForm;
import br.com.nord_tool_backend.form.AcademicoMateriaForm;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AcademicoRepository {

    List<AcademicoCursoDto> listarCursos(Long idDono);

    long contarCursos(Long idDono);

    Optional<AcademicoCursoDto> buscarCurso(Long idDono, Long id);

    Long inserirCurso(Long idDono, AcademicoCursoForm form);

    int alterarCurso(Long idDono, Long id, AcademicoCursoForm form);

    void tocarCurso(Long id);

    int excluirCurso(Long idDono, Long id);

    List<AcademicoMateriaDto> listarMaterias(Long idCurso);

    Optional<AcademicoMateriaDto> buscarMateria(Long idDono, Long id);

    int proximaOrdem(Long idCurso);

    Long inserirMateria(Long idCurso, AcademicoMateriaForm form, int ordem);

    void alterarMateria(Long id, AcademicoMateriaForm form, int ordem);

    void excluirMateria(Long id);

    void ligarCaderno(Long idDono, Long idCaderno, Long idMateria);

    void ligarArquivo(Long idDono, Long idArquivo, Long idMateria);

    List<AcademicoAvaliacaoDto> listarAvaliacoes(Long idDono, Long idCurso, Long id);

    Long inserirAvaliacao(AcademicoAvaliacaoForm form, Long idCronograma);

    void alterarAvaliacao(Long id, AcademicoAvaliacaoForm form, Long idCronograma);

    void excluirAvaliacao(Long id);

    List<Long> cronogramaDoCurso(Long idCurso);

    List<Long> cronogramaDaMateria(Long idMateria);

    Long inserirCronograma(Long idDono, String nome, String horario, String observacao, String tag, LocalDate data);

    int alterarCronograma(Long idDono, Long id, String nome, String horario, String observacao, String tag, LocalDate data);

    void excluirCronograma(Long idDono, Long id);
}
