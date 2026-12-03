package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.AcessoAuditoriaDto;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/** Histórico das mudanças de acesso (FUNC-23). */
public interface AcessoAuditoriaRepository {

    @Data
    @AllArgsConstructor
    class Mudanca {
        private Long idUsuarioAlvo;
        private Integer idCargo;
        private String nmAlvo;
        private String cdModulo;
        private String cdDe;
        private String cdPara;
    }

    void registrar(List<Mudanca> mudancas, Long idAutor, LocalDateTime agora);

    List<AcessoAuditoriaDto> listar(int limite);
}
