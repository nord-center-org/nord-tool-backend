package br.com.nord_tool_backend.service.financeiro.importacao;

import java.util.List;

/**
 * Lê um formato de extrato (OFX, CSV, XLSX, PDF…). Cada formato é um bean; o serviço de importação escolhe o
 * primeiro que reconhece o conteúdo. O conteúdo fica só em memória.
 */
public interface LeitorExtrato {

    /** Código curto do formato, gravado na importação (ex.: OFX, CSV). */
    String formato();

    /** Reconhece o arquivo pelo conteúdo (e, como dica, pelo nome). */
    boolean reconhece(String nomeArquivo, byte[] conteudo);

    /** Movimentações do extrato, sem as linhas de saldo. Arquivo ilegível → {@code ExtratoIlegivelException}. */
    List<MovimentoExtrato> ler(byte[] conteudo);
}
