package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.service.ModeloEmailService.EmailRenderizado;
import br.com.nord_tool_backend.service.ModeloEmailService.Modelo;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModeloEmailServiceImplTest {

    private final ModeloEmailServiceImpl service = new ModeloEmailServiceImpl("https://app.nord");

    static Map<String, String> exemplo(Modelo m) {
        Map<String, String> p = new HashMap<>();
        for (String nome : m.parametros()) {
            p.put(nome, switch (nome) {
                case "link" -> "https://app.nord/redefinir-senha?token=abc123";
                case "nome" -> "Ana <b>Souza</b>";
                default -> "valor-" + nome;
            });
        }
        return p;
    }

    @Test
    void todoModeloSaiEmHtmlComAMarcaEEmTextoComOsParametros() throws IOException {
        String saida = System.getProperty("nord.email.previa");
        for (Modelo m : Modelo.values()) {
            EmailRenderizado r = service.renderizar(m, exemplo(m));
            if (saida != null) {
                Files.writeString(Path.of(saida, m.arquivo() + ".html"), r.html());
                Files.writeString(Path.of(saida, m.arquivo() + ".txt"), r.texto());
            }
            assertEquals(m.assunto(), r.assunto());
            assertTrue(r.html().contains("cid:logo"), m + " sem logo embutido");
            assertTrue(r.html().contains("Você recebeu este e-mail porque"), m + " sem o motivo");
            assertFalse(r.html().contains("http://") || r.html().contains("<img src=\"http"), m + " com imagem ou endereço remoto sem HTTPS");
            assertFalse(Pattern.compile("\\sth:[a-z]+=").matcher(r.html()).find(), m + " com atributo do Thymeleaf sobrando");
            assertTrue(r.texto().contains("Você recebeu este e-mail porque"), m + " texto sem o motivo");
            assertTrue(r.texto().contains("https://app.nord"), m + " texto sem o endereço");
            assertFalse(r.texto().contains("[("), m + " texto com expressão sobrando");
            for (Map.Entry<String, String> p : exemplo(m).entrySet()) {
                assertTrue(r.texto().contains(p.getValue()), m + " texto sem " + p.getKey());
            }
            if (m.parametros().contains("nome")) {
                assertTrue(r.html().contains("Ana &lt;b&gt;Souza&lt;/b&gt;"), m + " sem escapar o nome");
            }
            if (m.parametros().contains("link")) {
                assertTrue(r.html().contains("href=\"https://app.nord/redefinir-senha?token=abc123\""), m + " sem o botão");
                assertTrue(r.html().contains(">https://app.nord/redefinir-senha?token=abc123<"), m + " sem o link em texto");
            }
        }
    }

    @Test
    void modeloSoUsaOsParametrosDeclarados() throws IOException {
        Pattern expr = Pattern.compile("\\$\\{(\\w+)}");
        for (Modelo m : Modelo.values()) {
            for (String sufixo : new String[]{".html", ".txt"}) {
                Set<String> usados = new HashSet<>();
                try (InputStream in = getClass().getClassLoader().getResourceAsStream("templates/email/" + m.arquivo() + sufixo)) {
                    assertNotNull(in, m.arquivo() + sufixo + " não existe");
                    Matcher x = expr.matcher(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                    while (x.find()) usados.add(x.group(1));
                }
                usados.remove("appUrl");
                assertEquals(m.parametros(), usados, m.arquivo() + sufixo);
            }
        }
    }

    @Test
    void parametroFaltandoSobrandoOuVazioFalha() {
        Map<String, String> p = exemplo(Modelo.NOVA_SENHA);
        p.remove("link");
        assertThrows(IllegalArgumentException.class, () -> service.renderizar(Modelo.NOVA_SENHA, p));
        Map<String, String> sobra = exemplo(Modelo.CADASTRO_APROVADO);
        sobra.put("extra", "x");
        assertThrows(IllegalArgumentException.class, () -> service.renderizar(Modelo.CADASTRO_APROVADO, sobra));
        Map<String, String> vazio = exemplo(Modelo.CADASTRO_APROVADO);
        vazio.put("nome", " ");
        assertThrows(IllegalArgumentException.class, () -> service.renderizar(Modelo.CADASTRO_APROVADO, vazio));
        assertThrows(IllegalArgumentException.class, () -> service.renderizar(Modelo.NOVA_SENHA, null));
    }

    @Test
    void semParametrosEEnderecoPadrao() {
        EmailRenderizado r = new ModeloEmailServiceImpl(" ").renderizar(Modelo.CONTA_EXCLUIDA, null);
        assertTrue(r.texto().contains("https://nordtool.up.railway.app"));
        assertEquals("conta-excluida", Modelo.CONTA_EXCLUIDA.arquivo());
    }
}
