package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.domain.FinanceiroImportacao;
import br.com.nord_tool_backend.domain.FinanceiroLancamento;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Importações de extrato (SPEC-39 E02), sempre no escopo do dono. */
public interface FinanceiroImportacaoRepository {

    Long inserir(FinanceiroImportacao i);

    /** Grava o período e as contagens depois de processar o arquivo. */
    void gravarTotais(FinanceiroImportacao i);

    /** As 50 mais recentes. */
    List<FinanceiroImportacao> listar();

    Optional<FinanceiroImportacao> buscar(Long id);

    /** Apaga os lançamentos da importação em meses abertos; devolve quantos saíram. */
    int desfazerLancamentos(Long id);

    int contarLancamentos(Long id);

    void marcarDesfeita(Long id);

    /** SPEC-39 E13: lançamentos do dono com data no período, para conferir o extrato contra o que já existe. */
    List<FinanceiroLancamento> candidatos(LocalDate inicio, LocalDate fim);

    /** Um manual que o extrato confirmou passa a pago ou recebido (se ainda não estava). */
    void confirmar(Long idLancamento);

    /** SPEC-39 E14: marca o lançamento como um lado da transferência {@code par}, na categoria de transferência. */
    void parear(Long idLancamento, Long par, Long idCategoria);

    /** Tira o lançamento do par e o põe na categoria indicada; devolve 1 se ele era transferência. */
    int soltar(Long idLancamento, Long idCategoria);

    /** Antes de desfazer a importação: o outro lado das transferências dela fica para revisar. */
    void soltarDaImportacao(Long idImportacao);

    /** Põe a marca "Revisar" com o motivo. */
    void marcarRevisar(Long idLancamento, String motivo);

    /** Tira a marca "Revisar"; devolve 1 se o lançamento estava marcado. */
    int marcarRevisado(Long idLancamento);
}
