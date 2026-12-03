package br.com.nord_tool_backend.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Controle de treinamentos: modelos de importação, registros e resultado da importação. */
public final class TreinamentoDto {
    private TreinamentoDto() {
    }

    @Data
    public static class Modelo {
        private Long id;
        private String nmModelo;
        private List<String> colunas = new ArrayList<>();
        /** Coluna da planilha → campo de destino (funcionario, treinamento, funcao, empresa, documento, data, validade, ativo, avaliacao). */
        private Map<String, String> destinos;
        private String dhAtualizacao;
    }

    @Data
    public static class Registro {
        private Long id;
        private String nmFuncionario;
        private String nmTreinamento;
        private String nmFuncao;
        private String nmEmpresa;
        private String cdDocumento;
        private String dtTreinamento;
        private String dtValidade;
        private boolean ativo;
        private boolean avaliacaoPendente;
        private String dhImportacao;
    }

    @Data
    public static class Aviso {
        private final int linha;
        private final String mensagem;
    }

    @Data
    public static class Importacao {
        private boolean gravado;
        private int novos;
        private int atualizados;
        private int ignorados;
        private List<Aviso> erros = new ArrayList<>();
        private List<Aviso> duplicados = new ArrayList<>();
    }
}
