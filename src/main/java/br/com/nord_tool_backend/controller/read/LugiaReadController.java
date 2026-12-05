package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.dto.LugiaConversaDto;
import br.com.nord_tool_backend.dto.LugiaMensagemDto;
import br.com.nord_tool_backend.dto.LugiaModelosDto;
import br.com.nord_tool_backend.dto.LugiaAssistenteDto;
import br.com.nord_tool_backend.dto.LugiaPessoaDto;
import br.com.nord_tool_backend.service.LugiaService;
import br.com.nord_tool_backend.service.LugiaTempoRealService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/nord-tool/lugia")
@Tag(name = "Lugia", description = "Chat com Claude, ChatGPT e Gemini e agente executor")
public class LugiaReadController implements BaseResponse {

    private final LugiaService service;
    private final LugiaTempoRealService tempoReal;

    @Operation(summary = "v8: avisos na hora (SSE) das conversas com pessoa; o evento traz só o id da conversa")
    @GetMapping(value = "/eventos", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> eventos() {
        // Sem cache e sem buffer no proxy (Railway/nginx): o aviso tem que sair na hora.
        return ResponseEntity.ok()
                .header("Cache-Control", "no-cache")
                .header("X-Accel-Buffering", "no")
                .body(tempoReal.inscrever());
    }

    @Operation(summary = "Modelos disponíveis, nível do usuário e se o modo executar está liberado")
    @GetMapping("/modelos")
    public ResponseEntity<ApiResponseBody<LugiaModelosDto>> modelos() {
        return ok(service.modelos());
    }

    @Operation(summary = "Conversas do usuário")
    @GetMapping("/conversas")
    public ResponseEntity<ApiResponseBody<List<LugiaConversaDto>>> conversas() {
        return ok(service.conversas());
    }

    @Operation(summary = "Pessoas com quem dá para conversar dentro do chat (v5, sem IA)")
    @GetMapping("/pessoas")
    public ResponseEntity<ApiResponseBody<List<LugiaPessoaDto>>> pessoas() {
        return ok(service.pessoas());
    }

    @Operation(summary = "v7: assistentes humanos (ex.: Rodolfo) para conversar no chat")
    @GetMapping("/assistentes")
    public ResponseEntity<ApiResponseBody<List<LugiaAssistenteDto>>> assistentes() {
        return ok(service.assistentes());
    }

    @Operation(summary = "Mensagens da conversa (anexos sem o conteúdo)")
    @GetMapping("/conversas/{id}")
    public ResponseEntity<ApiResponseBody<List<LugiaMensagemDto>>> mensagens(@PathVariable Long id) {
        return ok(service.mensagens(id));
    }
}
