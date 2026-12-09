package br.com.nord_tool_backend.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** Central da Equipe v2: PRs e Actions de cada repositório da organização, como o GitHub mostra agora. */
@Data
public class CentralEntregasDto {
    /** Sem token ou organização no servidor: a tela explica o que falta e não mostra nada. */
    private boolean configurado;
    /** Permissão efetiva e configuração de merge para a conta consultando a Central. */
    private boolean mergeHabilitado;
    private boolean githubConexaoDisponivel;
    private boolean githubConectado;
    private String githubLogin;
    private String organizacao;
    /** Quando o servidor consultou o GitHub (ISO-8601). */
    private String atualizadoEm;
    /** Falha geral (ex.: token inválido); falhas de um repositório ficam no próprio repositório. */
    private String erro;
    private List<Repositorio> repositorios = new ArrayList<>();

    @Data
    public static class Repositorio {
        private String nome;
        private String url;
        private String erro;
        private List<Pr> abertos = new ArrayList<>();
        /** Mesclados nos últimos 7 dias, do mais recente para o mais antigo. */
        private List<Pr> mesclados = new ArrayList<>();
        private List<Execucao> execucoes = new ArrayList<>();
    }

    @Data
    public static class Pr {
        private int numero;
        private String titulo;
        private String autor;
        private String branch;
        private String origem;
        private String destino;
        private String headSha;
        private Boolean mergeavel;
        private String url;
        private boolean rascunho;
        /** SUCESSO, FALHA, RODANDO, SEM_CI (só nos abertos). */
        private String ci;
        private String atualizadoEm;
        private String mescladoEm;
    }

    @Data
    public static class Execucao {
        private long id;
        private String nome;
        private String branch;
        private String evento;
        /** queued, in_progress, completed... (como o GitHub manda). */
        private String status;
        /** success, failure, cancelled, skipped... (nulo enquanto roda). */
        private String conclusao;
        private String commit;
        private String iniciadoEm;
        private String atualizadoEm;
        private String url;
    }

    @Data
    public static class Job {
        private long id;
        private String nome;
        private String status;
        private String conclusao;
        private String url;
        private List<Etapa> etapas = new ArrayList<>();
    }

    @Data
    public static class Etapa {
        private String nome;
        private String status;
        private String conclusao;
    }

    @Data
    public static class ResultadoMerge {
        private final boolean mesclado;
        private final String sha;
    }
}
