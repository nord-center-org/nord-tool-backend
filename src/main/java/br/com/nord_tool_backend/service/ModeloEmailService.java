package br.com.nord_tool_backend.service;

import java.util.Map;
import java.util.Set;

/**
 * SPEC-38 E02: modelos de e-mail com a marca, em HTML e em texto, preenchidos pelo Thymeleaf (P4: só e-mail, sem
 * telas). O modelo fica em {@code templates/email/<arquivo>.html} e {@code .txt}; o logo vai embutido (cid:logo).
 */
public interface ModeloEmailService {

    /** Falha (IllegalArgumentException) se faltar ou sobrar parâmetro: o erro aparece no teste, não no envio. */
    EmailRenderizado renderizar(Modelo modelo, Map<String, String> parametros);

    record EmailRenderizado(String assunto, String html, String texto) {
    }

    /** Assunto e parâmetros de cada aviso. {@code appUrl} entra sozinho, pelo renderizador. */
    enum Modelo {
        CONFIRMACAO_EMAIL("NordTool — confirme o seu e-mail", "nome", "link", "dias", "diasSemConfirmar"),
        CADASTRO_REPETIDO("NordTool — tentativa de cadastro"),
        NOVA_SENHA("NordTool — criar nova senha", "nome", "link", "minutos"),
        SENHA_REDEFINIDA("NordTool — sua senha foi redefinida", "nome", "senhaProvisoria", "horas"),
        CADASTRO_APROVADO("NordTool — cadastro aprovado", "nome"),
        EXCLUSAO_PEDIDA("NordTool — pedido de exclusão da conta", "nome", "ate"),
        EXCLUSAO_CANCELADA("NordTool — exclusão da conta cancelada", "nome"),
        CONTA_EXCLUIDA("NordTool — conta excluída");

        private final String assunto;
        private final Set<String> parametros;

        Modelo(String assunto, String... parametros) {
            this.assunto = assunto;
            this.parametros = Set.of(parametros);
        }

        public String assunto() {
            return assunto;
        }

        public Set<String> parametros() {
            return parametros;
        }

        /** Nome do arquivo: CONFIRMACAO_EMAIL vira confirmacao-email. */
        public String arquivo() {
            return name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
        }
    }
}
