package br.com.nord_tool_backend.controller.write;

import br.com.nord_tool_backend.controller.response.BaseResponse;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.form.GameNomeCatalogoForm;
import javax.validation.Valid;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.impl.CatalogoIsoDisco;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.file.Path;
import java.util.NoSuchElementException;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/nord-tool/games/biblioteca/isos")
@ConditionalOnProperty(name = "nord-tool.games.isos.enabled", havingValue = "true")
public class GameIsoCatalogoController implements BaseResponse {
    private final CatalogoIsoDisco disco;
    private final AutorizacaoService autorizacao;

    public GameIsoCatalogoController(AutorizacaoService autorizacao,
            @Value("${nord-tool.games.isos.diretorio}") String diretorio,
            @Value("${nord-tool.games.isos.cota-bytes:48318382080}") long cota,
            @Value("${nord-tool.games.isos.vagas:12}") int vagas) throws IOException {
        this.autorizacao = autorizacao;
        this.disco = new CatalogoIsoDisco(Path.of(diretorio), cota, vagas);
    }

    @GetMapping
    public ResponseEntity<?> listar() {
        autorizacao.exigir(Modulo.GAMES, Acao.LEITURA);
        return semCache(java.util.Map.of("itens", lidar(disco::listar)));
    }

    @PatchMapping("/{id}/nome")
    public ResponseEntity<?> renomear(@PathVariable UUID id, @Valid @RequestBody GameNomeCatalogoForm form) {
        admin();
        return semCache(lidar(() -> disco.renomear(id, form.getNome())));
    }

    @GetMapping("/{id}/manifesto")
    public ResponseEntity<?> manifesto(@PathVariable UUID id) {
        autorizacao.exigir(Modulo.GAMES, Acao.LEITURA);
        return semCache(lidar(() -> disco.publicado(id)));
    }

    @GetMapping("/{id}/blocos/{indice}")
    public ResponseEntity<byte[]> baixar(@PathVariable UUID id, @PathVariable int indice) {
        autorizacao.exigir(Modulo.GAMES, Acao.LEITURA);
        byte[] bytes = lidar(() -> disco.baixar(id, indice));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(bytes.length).header("X-Content-Type-Options", "nosniff").body(bytes);
    }

    @PostMapping("/envios")
    public ResponseEntity<?> iniciar(@RequestBody Envio envio) {
        long dono = admin();
        if (!envio.distribuicaoConfirmada) throw new EntradaInvalidaException("Confirme a autorizacao para disponibilizar o jogo.");
        return semCache(lidar(() -> disco.iniciar(dono, envio.nome, envio.bytes)));
    }

    @GetMapping("/envios/{id}")
    public ResponseEntity<?> envio(@PathVariable UUID id) {
        long dono = admin();
        return semCache(lidar(() -> disco.envio(dono, id)));
    }

    @PutMapping(value = "/envios/{id}/blocos/{indice}", consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<?> bloco(@PathVariable UUID id, @PathVariable int indice,
            @RequestParam String hash, HttpServletRequest req) {
        long dono = admin();
        if (req.getContentLengthLong() > CatalogoIsoDisco.BLOCO) throw new EntradaInvalidaException("Bloco maior que 4 MiB.");
        return lidar(() -> {
            disco.bloco(dono, id, indice, hash, req.getInputStream());
            return noContent();
        });
    }

    @PostMapping("/envios/{id}/concluir")
    public ResponseEntity<?> concluir(@PathVariable UUID id) {
        long dono = admin();
        return semCache(lidar(() -> disco.publicar(dono, id)));
    }

    @DeleteMapping("/envios/{id}")
    public ResponseEntity<?> cancelar(@PathVariable UUID id) {
        long dono = admin();
        return lidar(() -> { disco.cancelar(dono, id); return noContent(); });
    }

    private long admin() { return autorizacao.exigir(Modulo.GAMES, Acao.ADMIN).getId(); }

    private ResponseEntity<?> semCache(Object corpo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(corpo).getBody());
    }

    private static <T> T lidar(Operacao<T> operacao) {
        try { return operacao.executar(); }
        catch (NoSuchElementException e) { throw new NaoEncontradoException("ISO nao encontrada."); }
        catch (IllegalArgumentException e) { throw new EntradaInvalidaException(e.getMessage()); }
        catch (IOException e) { throw new IllegalStateException("O armazenamento de ISOs esta indisponivel.", e); }
    }

    private interface Operacao<T> { T executar() throws IOException; }

    public static class Envio {
        public String nome;
        public long bytes;
        public boolean distribuicaoConfirmada;
    }
}
