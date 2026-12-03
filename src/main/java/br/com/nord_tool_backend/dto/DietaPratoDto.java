package br.com.nord_tool_backend.dto;

import br.com.nord_tool_backend.form.DietaItemForm;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Prato de um dia ou receita salva (receita: dtPrato nulo). */
@Data
public class DietaPratoDto {
    private Long id;
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    private LocalDate dtPrato;
    private String nmPrato;
    private List<DietaItemForm> itens = new ArrayList<>();
    /** JSON dos itens como está no banco; o serviço converte em {@link #itens}. */
    @JsonIgnore
    private String txItens;
}
