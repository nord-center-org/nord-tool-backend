package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.AcademicoAvaliacaoDto;
import br.com.nord_tool_backend.dto.AcademicoCursoDto;
import br.com.nord_tool_backend.dto.AcademicoMateriaDto;
import br.com.nord_tool_backend.dto.AcademicoMaterialDto;
import br.com.nord_tool_backend.form.AcademicoAvaliacaoForm;
import br.com.nord_tool_backend.form.AcademicoCursoForm;
import br.com.nord_tool_backend.form.AcademicoMateriaForm;
import br.com.nord_tool_backend.form.AcademicoMaterialForm;
import br.com.nord_tool_backend.service.AcademicoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/academico")
@Tag(name = "Acadêmico", description = "Cursos, matérias e provas/entregas (dados do usuário logado)")
public class AcademicoWriteController implements BaseResponse {

    private final AcademicoService service;

    @Operation(summary = "Cria um curso (com as matérias e, se pedido, um caderno por matéria)")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/cursos")
    public ResponseEntity<ApiResponseBody<AcademicoCursoDto>> criarCurso(@Valid @RequestBody AcademicoCursoForm form) {
        return created(service.criarCurso(form));
    }

    @Operation(summary = "Altera nome, instituição, período e ementa do curso")
    @PutMapping("/cursos/{id}")
    public ResponseEntity<ApiResponseBody<AcademicoCursoDto>> alterarCurso(@PathVariable Long id, @Valid @RequestBody AcademicoCursoForm form) {
        return ok(service.alterarCurso(id, form));
    }

    @Operation(summary = "Exclui o curso (os cadernos continuam no Bloco de notas)")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/cursos/{id}")
    public ResponseEntity<ApiResponseBody<Void>> excluirCurso(@PathVariable Long id) {
        service.excluirCurso(id);
        return noContent();
    }

    @Operation(summary = "Adiciona uma matéria ao curso")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/cursos/{id}/materias")
    public ResponseEntity<ApiResponseBody<AcademicoMateriaDto>> criarMateria(@PathVariable Long id, @Valid @RequestBody AcademicoMateriaForm form) {
        return created(service.criarMateria(id, form));
    }

    @Operation(summary = "Altera uma matéria")
    @PutMapping("/materias/{id}")
    public ResponseEntity<ApiResponseBody<AcademicoMateriaDto>> alterarMateria(@PathVariable Long id, @Valid @RequestBody AcademicoMateriaForm form) {
        return ok(service.alterarMateria(id, form));
    }

    @Operation(summary = "Exclui uma matéria (os cadernos continuam no Bloco de notas)")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/materias/{id}")
    public ResponseEntity<ApiResponseBody<Void>> excluirMateria(@PathVariable Long id) {
        service.excluirMateria(id);
        return noContent();
    }

    @Operation(summary = "Cria um caderno, planilha ou documento no Bloco de notas, ligado à matéria")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/materias/{id}/materiais")
    public ResponseEntity<ApiResponseBody<AcademicoMaterialDto>> criarMaterial(@PathVariable Long id, @Valid @RequestBody AcademicoMaterialForm form) {
        return created(service.criarMaterial(id, form));
    }

    @Operation(summary = "Liga um item do Bloco de notas a uma matéria (sem idMateria, desliga)")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PutMapping("/materiais/{tipo}/{id}")
    public ResponseEntity<ApiResponseBody<Void>> ligarMaterial(@PathVariable String tipo, @PathVariable Long id,
                                                               @RequestParam(value = "idMateria", required = false) Long idMateria) {
        service.ligarMaterial(tipo, id, idMateria);
        return noContent();
    }

    @Operation(summary = "Cria uma prova, entrega ou trabalho (e o item no Cronograma semanal)")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/avaliacoes")
    public ResponseEntity<ApiResponseBody<AcademicoAvaliacaoDto>> criarAvaliacao(@Valid @RequestBody AcademicoAvaliacaoForm form) {
        return created(service.criarAvaliacao(form));
    }

    @Operation(summary = "Altera uma avaliação (e o item no cronograma)")
    @PutMapping("/avaliacoes/{id}")
    public ResponseEntity<ApiResponseBody<AcademicoAvaliacaoDto>> alterarAvaliacao(@PathVariable Long id, @Valid @RequestBody AcademicoAvaliacaoForm form) {
        return ok(service.alterarAvaliacao(id, form));
    }

    @Operation(summary = "Exclui uma avaliação (e o item no cronograma)")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/avaliacoes/{id}")
    public ResponseEntity<ApiResponseBody<Void>> excluirAvaliacao(@PathVariable Long id) {
        service.excluirAvaliacao(id);
        return noContent();
    }
}
