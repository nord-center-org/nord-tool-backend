package br.com.nord_tool_backend.form;

import lombok.Data;

import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.util.List;
import java.util.Map;

/** Linhas já traduzidas pelo modelo (campo de destino → valor da célula). simular=true só faz a prévia. */
@Data
public class TreinamentoImportacaoForm {
    @NotNull(message = "Envie as linhas da planilha")
    @Size(max = 20000, message = "A planilha pode ter no máximo 20.000 linhas")
    private List<Map<String, String>> linhas;
    /** Usado quando a planilha não tem a coluna do treinamento (ex.: planilha de um treinamento só). */
    private String treinamentoPadrao;
    private boolean simular = true;
}
