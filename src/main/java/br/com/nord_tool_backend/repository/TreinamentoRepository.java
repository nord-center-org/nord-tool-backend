package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.TreinamentoDto;
import lombok.Value;

import java.util.List;
import java.util.Set;

public interface TreinamentoRepository {
    /** Registro pronto para gravar (já validado). Datas em yyyy-MM-dd ou null. */
    @Value
    class Linha {
        String funcionario;
        String treinamento;
        String funcao;
        String empresa;
        String documento;
        String data;
        String validade;
        boolean ativo;
        boolean avaliacao;
    }

    /** Modelo cru: id, nome, config (JSON) e data. */
    @lombok.Data
    class ModeloBruto {
        private Long id;
        private String nmModelo;
        private String txConfig;
        private String dhAtualizacao;
    }

    List<ModeloBruto> modelos(Long idObra, Long id);

    boolean nomeEmUso(Long idObra, String nome, Long idIgnorar);

    Long inserirModelo(Long idObra, String nome, String config, Long idUsuario);

    int alterarModelo(Long idObra, Long id, String nome, String config, Long idUsuario);

    int excluirModelo(Long idObra, Long id);

    List<TreinamentoDto.Registro> registros(Long idObra);

    Set<String> chaves(Long idObra);

    void gravar(Long idObra, List<Linha> linhas, Long idUsuario);

    int excluirRegistro(Long idObra, Long id);
}
