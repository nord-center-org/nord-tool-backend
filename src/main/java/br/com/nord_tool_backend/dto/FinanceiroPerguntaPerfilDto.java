package br.com.nord_tool_backend.dto;

import java.util.List;

/** Uma pergunta do questionário de perfil (SPEC-39 E10). Os pontos ficam só no servidor. */
public record FinanceiroPerguntaPerfilDto(String cdPergunta, String dsPergunta, List<Opcao> opcoes) {

    public record Opcao(String cdOpcao, String dsOpcao) {
    }
}
