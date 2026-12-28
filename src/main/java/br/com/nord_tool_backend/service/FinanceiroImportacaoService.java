package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.FinanceiroImportacaoDto;
import br.com.nord_tool_backend.dto.FinanceiroSugestaoCategoriaDto;
import br.com.nord_tool_backend.form.FinanceiroRegraCategoriaForm;

import java.util.List;

/** Importação de extrato na Gestão financeira (SPEC-39 E02): anexar basta, os lançamentos entram sozinhos. */
public interface FinanceiroImportacaoService {

    /**
     * Lê o extrato, lança cada movimentação como realizada (sem duplicar o que já entrou) e devolve o resumo.
     * {@code idPessoa} nulo usa a primeira pessoa ativa. O arquivo não é gravado.
     */
    FinanceiroImportacaoDto importar(String nomeArquivo, byte[] conteudo, Long idPessoa, String nmConta, Long idUsuario);

    /** Sem nome de conta (extrato de uma conta só). */
    default FinanceiroImportacaoDto importar(String nomeArquivo, byte[] conteudo, Long idPessoa, Long idUsuario) {
        return importar(nomeArquivo, conteudo, idPessoa, null, idUsuario);
    }

    /** SPEC-39 E13: a pessoa olhou o lançamento marcado "Revisar" e ele está certo. */
    void marcarRevisado(Long idLancamento);

    /** SPEC-39 E14: "Não é transferência": os dois lados saem do par e vão para "A classificar". */
    void desfazerTransferencia(Long idLancamento);

    /** SPEC-39 E14: "É transferência": pareia a saída e a entrada (mesmo valor, tipos opostos) e tira dos totais. */
    void confirmarTransferencia(Long idLancamento, Long idPar);

    List<FinanceiroImportacaoDto> listar();

    /** Apaga os lançamentos da importação que estão em mês aberto e marca a importação como desfeita. */
    FinanceiroImportacaoDto desfazer(Long id);

    /** Os grupos de importados em "A classificar" (mesma descrição), dos maiores para os menores, até 30. */
    List<FinanceiroSugestaoCategoriaDto> sugestoesDeCategoria();

    /**
     * Grava a regra (descrição → categoria) para as próximas importações e já move para a categoria os importados
     * em "A classificar" com essa descrição, em mês aberto. Devolve quantos mudaram.
     */
    int aprenderCategoria(FinanceiroRegraCategoriaForm form, Long idUsuario);
}
