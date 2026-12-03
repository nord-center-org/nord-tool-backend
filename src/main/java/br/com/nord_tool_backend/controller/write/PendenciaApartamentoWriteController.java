package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.PendenciaApartamentoDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.service.PendenciaApartamentoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/pendencias-apartamento")
@Tag(name = "Pendências por apartamento", description = "Atividades da Escadinha marcadas em cada apartamento")
public class PendenciaApartamentoWriteController implements BaseResponse {

    private final PendenciaApartamentoService service;

    @Operation(summary = "Marca a atividade no apartamento: CONCLUIDA (Executado na Escadinha) ou PENDENCIA (Em execução), com foto e descrição")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponseBody<PendenciaApartamentoDto>> marcar(@RequestParam("apartamento") Long idApartamento,
            @RequestParam("torre") Long idTorre, @RequestParam("chave") String chave, @RequestParam("atividade") String atividade,
            @RequestParam("situacao") String situacao, @RequestParam(value = "descricao", required = false) String descricao,
            @RequestParam(value = "foto", required = false) MultipartFile foto) {
        byte[] bytes = null;
        if (foto != null && !foto.isEmpty()) {
            try {
                bytes = foto.getBytes();
            } catch (IOException ex) {
                throw new EntradaInvalidaException("Não foi possível ler a foto enviada", ex);
            }
        }
        String nome = foto == null || foto.getOriginalFilename() == null ? "foto.jpg" : foto.getOriginalFilename();
        return created(service.marcar(idApartamento, idTorre, chave, atividade, situacao, descricao, nome, bytes));
    }
}
