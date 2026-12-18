package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.dto.HealthDto;
import br.com.nord_tool_backend.service.ProntidaoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Rota antiga de health (SPEC-06 D1): devolve o readiness do Actuator, que inclui o banco. Com o banco fora
 * responde 503; a resposta não mostra componentes, versão nem detalhes.
 */
@RestController
@RequestMapping("/nord-tool")
@RequiredArgsConstructor
@Tag(name = "Health", description = "Endpoint Health")
public class HealthReadController {

    static final String PRONTO = "Retornando com sucesso";
    static final String INDISPONIVEL = "Indisponível";

    private final ProntidaoService prontidao;

    @GetMapping("/health")
    @Operation(summary = "Testa se a aplicação e o banco respondem (readiness): 200 ou 503")
    public ResponseEntity<HealthDto> getHealth() {
        boolean pronto = prontidao.pronta();
        HealthDto healthDto = new HealthDto();
        healthDto.setMessage(pronto ? PRONTO : INDISPONIVEL);
        return ResponseEntity.status(pronto ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE).body(healthDto);
    }
}
