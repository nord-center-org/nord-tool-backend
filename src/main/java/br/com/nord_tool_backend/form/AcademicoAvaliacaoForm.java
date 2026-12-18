package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

@Data
public class AcademicoAvaliacaoForm {
    @NotNull(message = "Escolha a matéria")
    private Long idMateria;
    @NotBlank(message = "Escolha o tipo")
    @Pattern(regexp = "^(PROVA|ENTREGA|TRABALHO)$", message = "Tipo inválido")
    private String cdTipo;
    @NotBlank(message = "Dê um título")
    @Size(max = 120, message = "O título tem no máximo 120 caracteres")
    private String nmTitulo;
    @NotNull(message = "Informe a data")
    private LocalDate dtAvaliacao;
    @Pattern(regexp = "^([01][0-9]|2[0-3]):[0-5][0-9]$", message = "Horário no formato HH:MM")
    private String nmHorario;
    @Size(max = 500, message = "A observação tem no máximo 500 caracteres")
    private String txObservacao;
    /** Coloca (ou mantém) no Cronograma semanal; padrão: sim. */
    private Boolean inCronograma;
}
