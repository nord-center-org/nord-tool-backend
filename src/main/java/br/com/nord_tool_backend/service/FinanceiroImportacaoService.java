package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.FinanceiroImportacaoDto;

import java.util.List;

/** Importação de extrato na Gestão financeira (SPEC-39 E02): anexar basta, os lançamentos entram sozinhos. */
public interface FinanceiroImportacaoService {

    /**
     * Lê o extrato, lança cada movimentação como realizada (sem duplicar o que já entrou) e devolve o resumo.
     * {@code idPessoa} nulo usa a primeira pessoa ativa. O arquivo não é gravado.
     */
    FinanceiroImportacaoDto importar(String nomeArquivo, byte[] conteudo, Long idPessoa, Long idUsuario);

    List<FinanceiroImportacaoDto> listar();

    /** Apaga os lançamentos da importação que estão em mês aberto e marca a importação como desfeita. */
    FinanceiroImportacaoDto desfazer(Long id);
}
