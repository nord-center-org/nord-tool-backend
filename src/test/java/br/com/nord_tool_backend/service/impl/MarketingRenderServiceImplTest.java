package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.MarketingRenderForm;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.MarketingRenderService;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MarketingRenderServiceImplTest {
    @TempDir Path spool;
    private final AutorizacaoService auth = mock(AutorizacaoService.class);
    private final UsuarioAutenticado pessoa = mock(UsuarioAutenticado.class);
    private MarketingRenderService servico;
    private final MarketingRenderForm form = new MarketingRenderForm();

    @BeforeEach void preparar() {
        when(auth.exigir(Modulo.MARKETING, Acao.ESCRITA)).thenReturn(pessoa);
        when(auth.exigir(Modulo.MARKETING, Acao.LEITURA)).thenReturn(pessoa);
        when(pessoa.getId()).thenReturn(72L);
        Clock clock = Clock.fixed(Instant.parse("2026-12-04T18:00:00Z"), ZoneOffset.UTC);
        servico = new MarketingRenderServiceImpl(spool.toString(), new JsonMapper(), auth, clock);
        form.setGancho("Menos copia e cola?");
        form.setCta("Solicite acesso");
        form.setRoteiro("Confira como funciona a Caixinha do NordTool.");
    }

    @Test void criaDemoEPreservaIsolamentoDaMidia() throws Exception {
        assertTrue(servico.listar().isEmpty());
        MarketingRenderService.Trabalho job = servico.criar(form);
        assertEquals("NA_FILA", job.getEstado());
        assertTrue(Files.readString(spool.resolve("entrada").resolve(job.getId()).resolve("job.json"))
                .contains("\"demo_ficticia\":true"));
        when(pessoa.getId()).thenReturn(73L);
        assertTrue(servico.listar().isEmpty());
        assertThrows(NaoEncontradoException.class, () -> servico.artefato(job.getId(), "video.mp4"));
        when(pessoa.getId()).thenReturn(72L);
        assertThrows(NaoEncontradoException.class, () -> servico.artefato(job.getId(), "video.mp4"));
        Path resultado = Files.createDirectories(spool.resolve("prontos").resolve(job.getId()));
        Files.writeString(resultado.resolve("resultado.json"), "{}");
        Files.writeString(resultado.resolve("video.mp4"), "arquivo de teste");
        assertEquals("PRONTO_PARA_REVISAO", servico.listar().get(0).getEstado());
        assertEquals(resultado.resolve("video.mp4"), servico.artefato(job.getId(), "video.mp4"));
        assertThrows(NaoEncontradoException.class, () -> servico.artefato(job.getId(), "resultado.json"));
        assertThrows(NaoEncontradoException.class, () -> servico.artefato("../" + job.getId(), "video.mp4"));
        verify(auth).exigir(Modulo.MARKETING, Acao.ESCRITA);
    }

    @Test void rejeitaVozOuTextoInvalidos() {
        form.setVoz("clone");
        assertThrows(EntradaInvalidaException.class, () -> servico.criar(form));
        form.setVoz("pm_alex");
        form.setRoteiro("linha\ninválida");
        assertThrows(EntradaInvalidaException.class, () -> servico.criar(form));
    }

    @Test void limitaBacklogEExibeFalha() throws Exception {
        for (int i = 0; i < 12; i++) servico.criar(form);
        assertThrows(EntradaInvalidaException.class, () -> servico.criar(form));
        var id = servico.listar().get(0).getId();
        Files.writeString(Files.createDirectories(spool.resolve("falhas")).resolve(id + ".json"), "{}");
        assertTrue(servico.listar().stream().anyMatch(p -> "FALHOU".equals(p.getEstado())));
        assertEquals("NA_FILA", servico.criar(form).getEstado());
    }
}
