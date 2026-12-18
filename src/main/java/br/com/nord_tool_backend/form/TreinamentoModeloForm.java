package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

@Data
public class TreinamentoModeloForm {
    @NotBlank(message = "Dê um nome ao modelo")
    @Size(max = 80, message = "O nome deve ter no máximo 80 caracteres")
    private String nmModelo;
    @NotNull(message = "Informe o cabeçalho da planilha")
    @Size(min = 1, max = 100, message = "O cabeçalho deve ter de 1 a 100 colunas")
    private List<String> colunas;
    @NotNull(message = "Escolha o destino das colunas")
    private Map<String, String> destinos;
}
