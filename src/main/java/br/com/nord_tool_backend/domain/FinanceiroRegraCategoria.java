package br.com.nord_tool_backend.domain;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** "Descrição do extrato que contém este padrão vai para esta categoria" (SPEC-39 E05), aprendida com a pessoa. */
@Getter @Setter @NoArgsConstructor
public class FinanceiroRegraCategoria extends GlobalDomain {
    private String dsPadrao;
    /** ENTRADA | SAIDA */
    private String cdTipo;
    private Long idCategoria;
}
