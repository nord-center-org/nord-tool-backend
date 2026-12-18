package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

@Data
public class SacVistosForm {
    @NotNull(message = "Informe os chamados")
    @Size(max = 300, message = "Muitos chamados de uma vez")
    private List<Long> ids;
}
