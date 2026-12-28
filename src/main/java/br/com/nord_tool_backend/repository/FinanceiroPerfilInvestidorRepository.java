package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.domain.FinanceiroPerfilInvestidor;

import java.util.Optional;

/** Perfil de investidor (SPEC-39 E10), sempre no escopo do dono. */
public interface FinanceiroPerfilInvestidorRepository {

    Optional<FinanceiroPerfilInvestidor> obter();

    /** Cria ou troca o perfil do dono. */
    void gravar(FinanceiroPerfilInvestidor perfil, Long idUsuario);
}
