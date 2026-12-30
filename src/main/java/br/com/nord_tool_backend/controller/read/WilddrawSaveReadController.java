package br.com.nord_tool_backend.controller.read;

import br.com.nord_tool_backend.controller.response.ApiResponseBody;
import br.com.nord_tool_backend.controller.response.NordHttpEnum;
import br.com.nord_tool_backend.service.impl.WilddrawSaveServico;
import br.com.nord_tool_backend.service.impl.WilddrawSaveServico.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Opt-in somente apos migracao revisada. Nenhuma operacao aceita id de usuario, saldo ou ranking. */
@RestController
@RequiredArgsConstructor
@ConditionalOnProperty(name="wilddraw.save.habilitado",havingValue="true")
@RequestMapping("/api/v1/nord-tool/games/wilddraw-save")
public class WilddrawSaveReadController {
    private final WilddrawSaveServico save;

    @GetMapping
    public ResponseEntity<ApiResponseBody<Visao>> consultar(){
        return resposta(true,save.ler());
    }

    private static <T> ResponseEntity<ApiResponseBody<T>> resposta(boolean ok,T resultado){
        var status=ok?NordHttpEnum.HTTP_200:NordHttpEnum.HTTP_409;
        return ResponseEntity.status(status.getStatus()).cacheControl(CacheControl.noStore())
                .body(new ApiResponseBody<>(status,status.getMensagem(),resultado));
    }

}
