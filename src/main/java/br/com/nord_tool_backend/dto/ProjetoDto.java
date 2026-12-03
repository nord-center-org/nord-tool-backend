package br.com.nord_tool_backend.dto;

import lombok.Data;

/** Controle de projetos: pessoas ativas do TRC e entregas de folhas. */
public final class ProjetoDto {
    private ProjetoDto() {
    }

    @Data
    public static class Pessoa {
        private String nmFuncionario;
        private String nmFuncao;
    }

    @Data
    public static class Entrega {
        private Long id;
        private String nmProjeto;
        private String nmDisciplina;
        private String cdFolha;
        private String nmLiberadoPara;
        private String nmFuncao;
        private String txObservacao;
        private String dhEntrega;
        /** Quem liberou. */
        private String nmUsuario;
        /** 1 na primeira entrega da folha para a pessoa, 2 na reentrega, e assim por diante. */
        private int nrEntrega;
    }
}
