package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.AcademicoAvaliacaoDto;
import br.com.nord_tool_backend.dto.AcademicoCursoDto;
import br.com.nord_tool_backend.service.AcademicoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/academico")
@Tag(name = "Acadêmico", description = "Cursos, matérias e provas/entregas (dados do usuário logado)")
public class AcademicoReadController implements BaseResponse {

    private final AcademicoService service;

    @Operation(summary = "Cursos de quem está logado")
    @GetMapping("/cursos")
    public ResponseEntity<ApiResponseBody<List<AcademicoCursoDto>>> cursos() {
        return ok(service.cursos());
    }

    @Operation(summary = "Um curso com as matérias")
    @GetMapping("/cursos/{id}")
    public ResponseEntity<ApiResponseBody<AcademicoCursoDto>> curso(@PathVariable Long id) {
        return ok(service.curso(id));
    }

    @Operation(summary = "Provas, entregas e trabalhos (de um curso ou de todos)")
    @GetMapping("/avaliacoes")
    public ResponseEntity<ApiResponseBody<List<AcademicoAvaliacaoDto>>> avaliacoes(@RequestParam(value = "idCurso", required = false) Long idCurso) {
        return ok(service.avaliacoes(idCurso));
    }
}
