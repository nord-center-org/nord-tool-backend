package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.DietaPratoDto;
import br.com.nord_tool_backend.dto.MedidaCorporalDto;
import br.com.nord_tool_backend.form.DietaPerfilForm;
import br.com.nord_tool_backend.service.TreinoSaudeService;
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
@RequestMapping("/api/v1/nord-tool/treinos")
@Tag(name = "Treinos", description = "Fichas de treino e sessões (dados do usuário logado)")
public class TreinoSaudeReadController implements BaseResponse {

    private final TreinoSaudeService service;

    @Operation(summary = "Perfil da calculadora de dieta (null se ainda não preenchido)")
    @GetMapping("/dieta/perfil")
    public ResponseEntity<ApiResponseBody<DietaPerfilForm>> perfil() {
        return ok(service.perfil());
    }

    @Operation(summary = "Pratos lançados entre duas datas (padrão: hoje; no máximo 62 dias)")
    @GetMapping("/dieta/pratos")
    public ResponseEntity<ApiResponseBody<List<DietaPratoDto>>> pratos(
            @RequestParam(value = "de", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(value = "ate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate) {
        return ok(service.pratos(de, ate));
    }

    @Operation(summary = "Receitas salvas")
    @GetMapping("/dieta/receitas")
    public ResponseEntity<ApiResponseBody<List<DietaPratoDto>>> receitas() {
        return ok(service.receitas());
    }

    @Operation(summary = "Medidas corporais (mais recentes primeiro, até 400)")
    @GetMapping("/medidas")
    public ResponseEntity<ApiResponseBody<List<MedidaCorporalDto>>> medidas() {
        return ok(service.medidas());
    }
}
