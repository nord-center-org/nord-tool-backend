package br.com.nord_tool_backend.service.investimento.prospeccao;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Séries públicas e gratuitas do Banco Central (API SGS, sem token) para a prospecção (SPEC-39 E11): 432 Selic meta,
 * 4389 CDI anualizado e 13522 IPCA de 12 meses. Falha vira valor nulo, nunca erro para a tela.
 */
@Component @Slf4j
public class BancoCentralSgsProvider {

    static final int SELIC = 432;
    static final int CDI = 4389;
    static final int IPCA_12M = 13522;
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final RestTemplate http;
    private final String url;

    @Autowired
    public BancoCentralSgsProvider(RestTemplateBuilder builder,
                                   @Value("${nord-tool.prospeccao.sgs-url:https://api.bcb.gov.br/dados/serie}") String url) {
        this(builder.connectTimeout(Duration.ofSeconds(5)).readTimeout(Duration.ofSeconds(5)).build(), url);
    }

    public BancoCentralSgsProvider(RestTemplate http, String url) {
        this.http = http;
        this.url = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    public IndicadoresMercado indicadores() {
        Ponto selic = ultimo(SELIC);
        Ponto cdi = ultimo(CDI);
        Ponto ipca = ultimo(IPCA_12M);
        return new IndicadoresMercado(selic.valor, selic.data, cdi.valor, cdi.data, ipca.valor, ipca.data);
    }

    private record Ponto(BigDecimal valor, LocalDate data) {
    }

    private Ponto ultimo(int serie) {
        try {
            JsonNode lista = http.getForObject(url + "/bcdata.sgs." + serie + "/dados/ultimos/1?formato=json", JsonNode.class);
            if (lista == null || !lista.isArray() || lista.isEmpty()) return new Ponto(null, null);
            JsonNode p = lista.get(lista.size() - 1);
            return new Ponto(new BigDecimal(p.path("valor").asString("").trim()), LocalDate.parse(p.path("data").asString(""), DIA));
        } catch (Exception ex) {
            log.warn("Série {} do Banco Central indisponível: {}", serie, ex.getClass().getSimpleName());
            return new Ponto(null, null);
        }
    }
}
