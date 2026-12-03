package br.com.nord_tool_backend.dto;

import lombok.Data;

/** Uma mudança de acesso: de uma pessoa ou de um cargo, num módulo (ou no perfil/situação), de qual nível para qual. */
@Data
public class AcessoAuditoriaDto {
    private Long id;
    /** PESSOA ou CARGO. */
    private String tipo;
    private Long idUsuarioAlvo;
    private Integer idCargo;
    private String nmAlvo;
    private String cdModulo;
    private String cdDe;
    private String cdPara;
    private String nmAutor;
    /** yyyy-MM-ddTHH:mm:ss (hora de Brasília). */
    private String dhAlteracao;
}
