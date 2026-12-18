package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

@Data
public class RelatorioFotograficoForm {
    @NotBlank(message = "Informe o título do relatório")
    @Size(max = 150, message = "O título deve ter no máximo 150 caracteres")
    private String nmTitulo;

    @Size(max = 150, message = "O local deve ter no máximo 150 caracteres")
    private String nmLocal;

    /** yyyy-MM-dd */
    @NotNull(message = "Informe a data do relatório")
    private LocalDate dtRelatorio;

    /** Compatibilidade: sem cdLayout, vale o layout "R" + este número. Os dois vazios = o do modelo (ou R2). */
    private Integer nrFotosPagina;

    @Size(max = 10, message = "Layout inválido")
    private String cdLayout;

    /** Só na criação: copia os itens do modelo quando a lista de itens vier vazia. */
    private Long idModelo;

    /** Obrigatória na edição. */
    private Integer nrVersao;

    /** Na edição, a lista substitui os itens (ausentes são excluídos com as fotos). Nula = não mexe nos itens. */
    @Valid
    @Size(max = 100, message = "O relatório pode ter no máximo 100 itens")
    private List<RelatorioItemForm> itens;
}
