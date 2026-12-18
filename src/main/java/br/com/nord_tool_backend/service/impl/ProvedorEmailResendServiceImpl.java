package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.service.ProvedorEmailService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * SPEC-38 E04 (ADR-019): envio pela API HTTP do Resend. Ligado com NORD_EMAIL_PROVEDOR=RESEND; a chave vem de
 * NORD_EMAIL_API_KEY (nunca no repositório). Timeout curto: a fila tenta de novo. Endereço recusado (422) é falha
 * definitiva; cota (429), servidor fora (5xx), chave errada (401/403) e rede são temporárias, com o erro no log.
 */
@Service
@ConditionalOnProperty(prefix = "nord-tool.email", name = "provedor", havingValue = "RESEND")
public class ProvedorEmailResendServiceImpl implements ProvedorEmailService {

    static final Duration TIMEOUT = Duration.ofSeconds(10);
    private final HttpClient http;
    private final ObjectMapper mapper;
    private final String url;
    private final String chave;
    private final String remetente;
    private final String logo;

    @Autowired
    public ProvedorEmailResendServiceImpl(ObjectMapper mapper,
                                          @Value("${nord-tool.email.api-url:https://api.resend.com}") String url,
                                          @Value("${nord-tool.email.api-key:}") String chave,
                                          @Value("${nord-tool.mail.from:}") String remetente) {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(), mapper, url, chave, remetente);
    }

    ProvedorEmailResendServiceImpl(HttpClient http, ObjectMapper mapper, String url, String chave, String remetente) {
        this.http = http;
        this.mapper = mapper;
        this.url = (url == null ? "" : url.trim()).replaceAll("/+$", "");
        this.chave = chave == null ? "" : chave.trim();
        this.remetente = remetente == null ? "" : remetente.trim();
        this.logo = lerLogo();
    }

    private static String lerLogo() {
        try (InputStream in = ProvedorEmailSmtpServiceImpl.LOGO.getInputStream()) {
            return Base64.getEncoder().encodeToString(StreamUtils.copyToByteArray(in));
        } catch (IOException e) {
            throw new IllegalStateException("Logo do e-mail não encontrado", e);
        }
    }

    @Override
    public boolean configurado() {
        return !chave.isEmpty() && !remetente.isEmpty() && !url.isEmpty();
    }

    @Override
    public ResultadoEnvio enviar(String para, String assunto, String texto, String html) {
        if (!configurado()) return new ResultadoEnvio(Situacao.NAO_CONFIGURADO, null);
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("from", "NordTool <" + remetente + ">");
        corpo.put("to", List.of(para));
        corpo.put("subject", assunto);
        corpo.put("text", texto);
        if (html != null) {
            corpo.put("html", html);
            List<Map<String, String>> anexos = new ArrayList<>();
            anexos.add(Map.of("filename", "logo.png", "content", logo, "content_type", "image/png", "content_id", "logo"));
            corpo.put("attachments", anexos);
        }
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url + "/emails")).timeout(TIMEOUT)
                    .header("Authorization", "Bearer " + chave).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(corpo))).build();
            int status = http.send(req, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status >= 200 && status < 300) return ResultadoEnvio.ENVIADO;
            Situacao s = status == 422 || status == 400 ? Situacao.FALHA_DEFINITIVA : Situacao.FALHA_TEMPORARIA;
            return new ResultadoEnvio(s, "Http" + status);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new ResultadoEnvio(Situacao.FALHA_TEMPORARIA, e.getClass().getSimpleName());
        } catch (IOException | RuntimeException e) {
            return new ResultadoEnvio(Situacao.FALHA_TEMPORARIA, e.getClass().getSimpleName());
        }
    }
}
