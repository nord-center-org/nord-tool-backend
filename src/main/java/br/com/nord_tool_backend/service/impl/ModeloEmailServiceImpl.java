package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.service.ModeloEmailService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Motor próprio, só com os modelos de e-mail: o Thymeleaf não vira resolvedor de telas do Spring MVC. O HTML escapa os
 * parâmetros (th:text); o texto usa o modo TEXT, sem escape de HTML.
 */
@Service
public class ModeloEmailServiceImpl implements ModeloEmailService {

    static final String APP_URL = "appUrl";
    private final TemplateEngine html = motor(TemplateMode.HTML, ".html");
    private final TemplateEngine texto = motor(TemplateMode.TEXT, ".txt");
    private final String appUrl;

    public ModeloEmailServiceImpl(@Value("${nord-tool.app-url:}") String appUrl) {
        this.appUrl = appUrl == null || appUrl.isBlank() ? "https://nordtool.up.railway.app" : appUrl.trim();
    }

    private static TemplateEngine motor(TemplateMode modo, String sufixo) {
        ClassLoaderTemplateResolver r = new ClassLoaderTemplateResolver();
        r.setPrefix("templates/email/");
        r.setSuffix(sufixo);
        r.setTemplateMode(modo);
        r.setCharacterEncoding("UTF-8");
        r.setCacheable(true);
        TemplateEngine e = new TemplateEngine();
        e.setTemplateResolver(r);
        return e;
    }

    @Override
    public EmailRenderizado renderizar(Modelo modelo, Map<String, String> parametros) {
        Set<String> recebidos = parametros == null ? Set.of() : new HashSet<>(parametros.keySet());
        if (!recebidos.equals(modelo.parametros())) {
            throw new IllegalArgumentException("Parâmetros do modelo " + modelo + ": esperava " + modelo.parametros()
                    + ", recebeu " + recebidos);
        }
        for (String p : modelo.parametros()) {
            if (parametros.get(p) == null || parametros.get(p).isBlank()) {
                throw new IllegalArgumentException("Parâmetro vazio no modelo " + modelo + ": " + p);
            }
        }
        Map<String, Object> variaveis = new HashMap<>(parametros == null ? Map.of() : parametros);
        variaveis.put(APP_URL, appUrl);
        variaveis.put("assunto", modelo.assunto());
        Context ctx = new Context(Locale.forLanguageTag("pt-BR"), variaveis);
        return new EmailRenderizado(modelo.assunto(), html.process(modelo.arquivo(), ctx), texto.process(modelo.arquivo(), ctx).strip() + "\n");
    }
}
