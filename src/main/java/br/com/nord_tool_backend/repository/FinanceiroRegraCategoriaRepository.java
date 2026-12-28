package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.domain.FinanceiroLancamento;
import br.com.nord_tool_backend.domain.FinanceiroRegraCategoria;

import java.util.Collection;
import java.util.List;

/** Regras de categoria aprendidas (SPEC-39 E05), sempre no escopo do dono. */
public interface FinanceiroRegraCategoriaRepository {

    /** Da mais específica (padrão mais longo) para a mais geral. */
    List<FinanceiroRegraCategoria> listar();

    /** Cria ou troca a categoria da regra com o mesmo padrão e tipo. */
    void gravar(FinanceiroRegraCategoria regra, Long idUsuario);

    /** Lançamentos importados ainda nas categorias dadas ("A classificar"), em mês aberto. */
    List<FinanceiroLancamento> pendentes(Collection<Long> categorias);

    /** Muda a categoria só dos ids que ainda estão numa das categorias dadas; devolve quantos mudaram. */
    int reclassificar(Collection<Long> ids, Collection<Long> categorias, Long idCategoria);
}
