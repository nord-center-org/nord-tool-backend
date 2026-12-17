package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.ApartamentoControleChavesDto;
import br.com.nord_tool_backend.dto.ConfiguracaoControleChavesDto;
import br.com.nord_tool_backend.dto.DashboardControleChavesDto;
import br.com.nord_tool_backend.dto.FerramentaControleChavesDto;
import br.com.nord_tool_backend.dto.ObraControleChavesDto;
import br.com.nord_tool_backend.dto.PaginaRetiradasControleChavesDto;
import br.com.nord_tool_backend.dto.RetiradaControleChavesDto;
import br.com.nord_tool_backend.form.ConsultaHistoricoControleChavesForm;
import br.com.nord_tool_backend.service.ControleChavesService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/controleChaves")
@Tag(name = "Controle de Chaves", description = "Endpoints para consultar o controle de chaves")
public class ControleChavesReadController implements BaseResponse {

    private final ControleChavesService controleChavesService;

    @Operation(summary = "Usuários ativos que podem retirar chave ou ferramenta")
    @GetMapping("/pessoas")
    public ResponseEntity<ApiResponseBody<List<br.com.nord_tool_backend.dto.PessoaControleChavesDto>>> listarPessoas() {
        return ok(controleChavesService.listarPessoas());
    }

    @Operation(summary = "Listar obras ativas no controle de chaves")
    @GetMapping("/obras")
    public ResponseEntity<ApiResponseBody<List<ObraControleChavesDto>>> listarObras() {
        return ok(controleChavesService.listarObras());
    }

    @Operation(summary = "Listar apartamentos para seleção no controle de chaves (com quem está cada chave)")
    @GetMapping("/apartamentos")
    public ResponseEntity<ApiResponseBody<List<ApartamentoControleChavesDto>>> listarApartamentos(
            @RequestParam(value = "busca", required = false, defaultValue = "") String nmBusca,
            @RequestParam(value = "idObra", required = false) String idObra,
            @RequestParam(value = "grupo", required = false, defaultValue = "") String grupo,
            @RequestParam(value = "limite", required = false, defaultValue = "20") int nrQuantidadePorPagina,
            @RequestParam(value = "pagina", required = false, defaultValue = "0") int nrPagina) {
        return ok(controleChavesService.listarApartamentos(nmBusca, idObra, grupo, nrQuantidadePorPagina, nrPagina));
    }

    @Operation(summary = "Listar ferramentas para seleção no controle de chaves (sem obra = de todas)")
    @GetMapping("/ferramentas")
    public ResponseEntity<ApiResponseBody<List<FerramentaControleChavesDto>>> listarFerramentas(
            @RequestParam(value = "busca", required = false, defaultValue = "") String nmBusca,
            @RequestParam(value = "idObra", required = false) String idObra,
            @RequestParam(value = "limite", required = false, defaultValue = "20") int nrQuantidadePorPagina,
            @RequestParam(value = "pagina", required = false, defaultValue = "0") int nrPagina) {
        return ok(controleChavesService.listarFerramentas(nmBusca, idObra, nrQuantidadePorPagina, nrPagina));
    }

    @Operation(summary = "Indicadores, retiradas em aberto (da mais antiga) e chaves por pessoa")
    @GetMapping("/dashboard")
    public ResponseEntity<ApiResponseBody<DashboardControleChavesDto>> buscarDashboard(
            @RequestParam(value = "limiteAbertas", required = false, defaultValue = "200") int nrLimiteAbertas,
            @RequestParam(value = "idObra", required = false) String idObra) {
        return ok(controleChavesService.buscarDashboard(nrLimiteAbertas, idObra));
    }

    @Operation(summary = "Histórico de retiradas, filtrado e paginado no servidor")
    @GetMapping("/historico")
    public ResponseEntity<ApiResponseBody<PaginaRetiradasControleChavesDto>> listarHistorico(
            @RequestParam(value = "busca", required = false, defaultValue = "") String nmBusca,
            @RequestParam(value = "status", required = false, defaultValue = "") String nmStatusRequisicao,
            @RequestParam(value = "idObra", required = false) String idObra,
            @RequestParam(value = "de", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(value = "ate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(value = "idApartamento", required = false) Long idApartamento,
            @RequestParam(value = "idFerramenta", required = false) Long idFerramenta,
            @RequestParam(value = "idRetirante", required = false) Long idRetirante,
            @RequestParam(value = "limite", required = false, defaultValue = "20") int nrQuantidadePorPagina,
            @RequestParam(value = "pagina", required = false, defaultValue = "0") int nrPagina) {
        return ok(controleChavesService.listarHistorico(ConsultaHistoricoControleChavesForm.builder()
                .busca(nmBusca).status(nmStatusRequisicao).idObra(idObra).de(de).ate(ate)
                .idApartamentoVistoria(idApartamento).idFerramenta(idFerramenta).idUserRetirada(idRetirante)
                .limite(nrQuantidadePorPagina).pagina(nrPagina).build()));
    }

    @Operation(summary = "Achar a retirada em campo pelo código, pelo número ou pela etiqueta QR")
    @GetMapping("/retiradas/abertas/busca")
    public ResponseEntity<ApiResponseBody<RetiradaControleChavesDto>> buscarAbertaPorCodigo(
            @RequestParam(value = "codigo", required = false, defaultValue = "") String codigo) {
        return ok(controleChavesService.buscarAbertaPorCodigo(codigo));
    }

    @Operation(summary = "Cargos que podem liberar chaves e o que a pessoa logada pode fazer")
    @GetMapping("/configuracao")
    public ResponseEntity<ApiResponseBody<ConfiguracaoControleChavesDto>> buscarConfiguracao() {
        return ok(controleChavesService.buscarConfiguracao());
    }
}
