package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.AcademicoAvaliacaoDto;
import br.com.nord_tool_backend.dto.AcademicoCursoDto;
import br.com.nord_tool_backend.dto.AcademicoMateriaDto;
import br.com.nord_tool_backend.dto.AcademicoMaterialDto;
import br.com.nord_tool_backend.form.AcademicoAvaliacaoForm;
import br.com.nord_tool_backend.form.AcademicoCursoForm;
import br.com.nord_tool_backend.form.AcademicoMateriaForm;
import br.com.nord_tool_backend.form.AcademicoMaterialForm;

import java.util.List;

/** Acadêmico (FUNC-17): cursos de quem está logado, com matérias, material no Bloco de notas e provas/entregas. */
public interface AcademicoService {

    List<AcademicoCursoDto> cursos();

    /** O curso com as matérias. */
    AcademicoCursoDto curso(Long id);

    AcademicoCursoDto criarCurso(AcademicoCursoForm form);

    AcademicoCursoDto alterarCurso(Long id, AcademicoCursoForm form);

    /** Apaga o curso, as matérias e as avaliações (e os itens delas no cronograma); os cadernos ficam no Bloco de notas. */
    void excluirCurso(Long id);

    AcademicoMateriaDto criarMateria(Long idCurso, AcademicoMateriaForm form);

    AcademicoMateriaDto alterarMateria(Long id, AcademicoMateriaForm form);

    void excluirMateria(Long id);

    /** Cria um caderno, planilha ou documento no Bloco de notas, já ligado à matéria. */
    AcademicoMaterialDto criarMaterial(Long idMateria, AcademicoMaterialForm form);

    /** Liga (ou, com idMateria nulo, desliga) um item que já existe no Bloco de notas. */
    void ligarMaterial(String cdTipo, Long id, Long idMateria);

    List<AcademicoAvaliacaoDto> avaliacoes(Long idCurso);

    AcademicoAvaliacaoDto criarAvaliacao(AcademicoAvaliacaoForm form);

    AcademicoAvaliacaoDto alterarAvaliacao(Long id, AcademicoAvaliacaoForm form);

    void excluirAvaliacao(Long id);
}
