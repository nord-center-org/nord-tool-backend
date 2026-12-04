package br.com.nord_tool_backend.service.marketing;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class MarketingFilaPrivadaServiceImplTest {
    private static final String CONSULTA = TiktokProvider.API + "/post/publish/creator_info/query/";
    private static final String INICIAR = TiktokProvider.API + "/post/publish/video/init/";
    private static final String ESTADO = TiktokProvider.API + "/post/publish/status/fetch/";
    private static final String CRIADOR = "{\"data\":{\"creator_nickname\":\"Demo\",\"privacy_level_options\":[\"SELF_ONLY\"],\"max_video_post_duration_sec\":60},\"error\":{\"code\":\"ok\"}}";
    @TempDir Path pasta;

    private final RestTemplate http = new RestTemplate();
    private final MockRestServiceServer tikTok = MockRestServiceServer.bindTo(http).build();
    private final TiktokProvider provedor = new TiktokProvider(http, "app-demo", "segredo-demo");

    private VideoParaPublicar video(boolean publico) {
        return new VideoParaPublicar(pasta.resolve("demo.mp4"), 3500, "video/mp4", "Demo", "Legenda", publico, null);
    }

    @Test
    void enviaSomenteComoPrivadoComRotulos() {
        tikTok.expect(requestTo(CONSULTA)).andRespond(withSuccess(CRIADOR, MediaType.APPLICATION_JSON));
        tikTok.expect(requestTo(INICIAR)).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.post_info.privacy_level").value("SELF_ONLY"))
                .andExpect(jsonPath("$.post_info.disable_comment").value(true))
                .andExpect(jsonPath("$.post_info.brand_organic_toggle").value(true))
                .andExpect(jsonPath("$.post_info.brand_content_toggle").value(false))
                .andExpect(jsonPath("$.post_info.is_aigc").value(true))
                .andRespond(withSuccess("{\"data\":{\"publish_id\":\"demo\",\"upload_url\":\"https://open-upload.tiktokapis.com/video/\"}}", MediaType.APPLICATION_JSON));
        assertEquals("demo", provedor.prepararFilaPrivada("token", video(false), 24, true, true).publishId);
        tikTok.verify();
    }

    @Test
    void naoTrocaPublicoPorPrivadoENaoEnviaVideoLongo() {
        tikTok.expect(requestTo(CONSULTA)).andRespond(withSuccess(CRIADOR, MediaType.APPLICATION_JSON));
        tikTok.expect(requestTo(CONSULTA)).andRespond(withSuccess(CRIADOR, MediaType.APPLICATION_JSON));
        assertThrows(FalhaRedeException.class, () -> provedor.publicar("token", "conta", video(true)));
        assertThrows(FalhaRedeException.class, () -> provedor.prepararFilaPrivada("token", video(false), 70, false, false));
        tikTok.verify();
    }

    @Test
    void processamentoNaoContaComoPublicado() {
        tikTok.expect(requestTo(ESTADO)).andRespond(withSuccess("{\"data\":{\"status\":\"PROCESSING_UPLOAD\"}}", MediaType.APPLICATION_JSON));
        tikTok.expect(requestTo(ESTADO)).andRespond(withSuccess("{\"data\":{\"status\":\"PUBLISH_COMPLETE\"}}", MediaType.APPLICATION_JSON));
        assertEquals("PROCESSANDO", provedor.consultarFilaPrivada("token", "demo"));
        assertEquals("PRIVADO", provedor.consultarFilaPrivada("token", "demo"));
        tikTok.verify();
    }

    @Test
    void validaCabecalhoEDuracaoDoMp4() throws IOException {
        Path alvo = pasta.resolve("demo.mp4");
        ByteBuffer b = ByteBuffer.allocate(52);
        b.putInt(16).putInt(0x66747970).putLong(0);
        b.putInt(36).putInt(0x6d6f6f76);
        b.putInt(28).putInt(0x6d766864).putInt(0).putLong(0).putInt(1000).putInt(24500);
        Files.write(alvo, b.array());
        assertEquals(24.5, DuracaoMp4.segundos(alvo));
        Files.write(alvo, new byte[]{0, 1, 2, 3});
        assertThrows(IOException.class, () -> DuracaoMp4.segundos(alvo));
    }
}
