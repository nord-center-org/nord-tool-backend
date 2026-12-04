package br.com.nord_tool_backend.service;

import lombok.Data;
import java.io.IOException;
import java.time.Instant;
import java.util.List;

public interface LugiaOrquestracaoService {
    List<Pedido> listar() throws IOException;
    Pedido criar(String tarefa, List<String> provedores) throws IOException;
    Pedido aprovar(String id) throws IOException;
    Pedido cancelar(String id) throws IOException;
    Trabalho reservar(String provedor) throws IOException;
    void concluir(String id, String provedor, String reserva, String estado, String resultado) throws IOException;

    @Data class Pedido {
        private String id;
        private String tarefa;
        private Instant criadoEm;
        private boolean aprovado;
        private boolean cancelado;
        private List<Etapa> etapas;
    }

    @Data class Etapa {
        private String provedor;
        private String finalidade;
        private String estado;
        private String resultado;
        @com.fasterxml.jackson.annotation.JsonIgnore private String segredo;
        private Instant prazo;
    }

    @Data class Trabalho {
        private String id;
        private String provedor;
        private String tarefa;
        private String finalidade;
        private String reserva;
    }
}
