package br.com.nord_tool_backend.service.financeiro.importacao;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;

/** O arquivo parece ser do formato, mas não deu para ler as movimentações. A mensagem vai para a tela, sem dados. */
public class ExtratoIlegivelException extends EntradaInvalidaException {

    public ExtratoIlegivelException(String mensagem) {
        super(mensagem);
    }
}
