package br.com.nord_tool_backend.service;

/**
 * SPEC-38 E01: porta do envio de e-mail, como o {@code ArmazenamentoService} é para os arquivos. Quem envia de fato é
 * o adaptador escolhido em NORD_EMAIL_PROVEDOR ({@code SMTP} por padrão; o provedor por API vem na E04).
 */
public interface ProvedorEmailService {

    boolean configurado();

    /** Nunca lança: a falha volta no resultado, com a classe do erro e sem dado pessoal. */
    ResultadoEnvio enviar(String para, String assunto, String texto);

    enum Situacao {
        ENVIADO,
        /** Pode dar certo numa nova tentativa (servidor fora, timeout, cota). */
        FALHA_TEMPORARIA,
        /** Não adianta tentar de novo (endereço inválido ou recusado). */
        FALHA_DEFINITIVA,
        NAO_CONFIGURADO
    }

    record ResultadoEnvio(Situacao situacao, String erro) {
        public static final ResultadoEnvio ENVIADO = new ResultadoEnvio(Situacao.ENVIADO, null);

        public boolean enviado() {
            return situacao == Situacao.ENVIADO;
        }
    }
}
