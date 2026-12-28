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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Títulos à venda no Tesouro Direto (lista pública e gratuita do site, SPEC-39 E11). Só entram os títulos com taxa de
 * compra; os de renda (Renda+, Educa+) e os semestrais ficam de fora. Falha vira lista vazia.
 */
@Component @Slf4j
public class TesouroDiretoProvider {

    private final RestTemplate http;
    private final String url;

    @Autowired
    public TesouroDiretoProvider(RestTemplateBuilder builder, @Value("${nord-tool.prospeccao.tesouro-url:"
            + "https://www.tesourodireto.com.br/json/br/com/b3/tesourodireto/service/api/treasurybondsinfo.json}") String url) {
        this(builder.connectTimeout(Duration.ofSeconds(5)).readTimeout(Duration.ofSeconds(8)).build(), url);
    }

    public TesouroDiretoProvider(RestTemplate http, String url) {
        this.http = http;
        this.url = url;
    }

    public List<TituloTesouro> titulos() {
        List<TituloTesouro> lista = new ArrayList<>();
        try {
            JsonNode corpo = http.getForObject(url, JsonNode.class);
            if (corpo == null) return lista;
            for (JsonNode item : corpo.path("response").path("TrsrBdTradgList")) {
                JsonNode t = item.path("TrsrBd");
                String nome = t.path("nm").asString("").trim();
                JsonNode taxa = t.path("anulInvstmtRate");
                String indexador = indexador(nome);
                if (indexador == null || !taxa.isNumber() || taxa.decimalValue().signum() <= 0 && !"SELIC".equals(indexador)) continue;
                String venc = t.path("mtrtyDt").asString("");
                if (venc.length() < 10) continue;
                lista.add(new TituloTesouro(nome, indexador, LocalDate.parse(venc.substring(0, 10)), taxa.decimalValue()));
            }
        } catch (Exception ex) {
            log.warn("Taxas do Tesouro Direto indisponíveis: {}", ex.getClass().getSimpleName());
        }
        return lista;
    }

    /** SELIC, IPCA ou PREFIXADO; nulo para o que não entra na comparação. */
    static String indexador(String nome) {
        String n = nome.toLowerCase(Locale.ROOT);
        if (n.contains("juros semestrais") || n.contains("renda+") || n.contains("educa+")) return null;
        if (n.contains("selic")) return "SELIC";
        if (n.contains("ipca")) return "IPCA";
        if (n.contains("prefixado")) return "PREFIXADO";
        return null;
    }
}
