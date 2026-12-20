package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.WilddrawEventoDto.*;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.service.WilddrawEventoService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import javax.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/games/wilddraw-eventos")
public class WilddrawEventoController implements BaseResponse {
    private static final int MAX_BYTES = 400_000;
    private final WilddrawEventoService service;
    private final ObjectMapper json;

    @GetMapping("/{edicao}")
    public ResponseEntity<ApiResponseBody<Visao>> consultar(@PathVariable String edicao) {
        return ok(service.consultar(edicao));
    }

    @PostMapping("/{edicao}/tentativas")
    public ResponseEntity<ApiResponseBody<Tentativa>> iniciar(@PathVariable String edicao) {
        return created(service.iniciar(edicao));
    }

    @PostMapping(path = "/tentativas/{idTentativa}/finalizar", consumes = "application/json")
    public ResponseEntity<ApiResponseBody<Resultado>> finalizar(@PathVariable UUID idTentativa,
                                                                  HttpServletRequest request) throws IOException {
        byte[] entrada = request.getInputStream().readNBytes(MAX_BYTES + 1);
        if (entrada.length > MAX_BYTES) {
            throw new EntradaInvalidaException("Replay excede o tamanho permitido");
        }
        JsonNode dados;
        try {
            dados = json.reader().with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .readTree(entrada);
        } catch (JsonProcessingException ex) {
            throw new EntradaInvalidaException("Replay inválido");
        }
        if (dados == null || !dados.isObject() || dados.size() != 1 || !dados.has("quadros")) {
            throw new EntradaInvalidaException("Envie somente os quadros do replay");
        }
        return ok(service.finalizar(idTentativa, dados.get("quadros")));
    }
}
