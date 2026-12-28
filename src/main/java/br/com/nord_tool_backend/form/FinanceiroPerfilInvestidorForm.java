package br.com.nord_tool_backend.form;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.Map;

/** Respostas do questionário de perfil: código da pergunta → código da opção (SPEC-39 E10). */
@Data
public class FinanceiroPerfilInvestidorForm {
    @NotNull
    @Size(max = 20)
    private Map<String, String> respostas;
}
