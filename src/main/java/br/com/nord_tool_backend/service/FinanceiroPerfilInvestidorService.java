package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.FinanceiroPerfilInvestidorDto;
import br.com.nord_tool_backend.dto.FinanceiroPerguntaPerfilDto;
import br.com.nord_tool_backend.form.FinanceiroPerfilInvestidorForm;

import java.util.List;
import java.util.Optional;

/** SPEC-39 E10: questionário e perfil de investidor do dono. Só análise, nunca aplica dinheiro. */
public interface FinanceiroPerfilInvestidorService {

    List<FinanceiroPerguntaPerfilDto> questionario();

    /** Vazio enquanto o dono não respondeu. */
    Optional<FinanceiroPerfilInvestidorDto> obter();

    FinanceiroPerfilInvestidorDto responder(FinanceiroPerfilInvestidorForm form, Long idUsuario);
}
