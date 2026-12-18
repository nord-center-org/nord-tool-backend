package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

@Data
public class GameFavoritosForm {
    @NotNull(message = "Informe os favoritos")
    @Size(max = 50, message = "Favoritos demais")
    private List<String> jogos;
}
