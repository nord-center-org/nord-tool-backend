package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.Size;

/** Chave vazia apaga o Pix de contribuição (o botão some para todos). */
@Data
public class DoacaoPixForm {
    @Size(max = 77, message = "A chave Pix tem no máximo 77 caracteres")
    private String chave;
    @Size(max = 25, message = "O nome do recebedor tem no máximo 25 caracteres")
    private String nome;
    @Size(max = 15, message = "A cidade tem no máximo 15 caracteres")
    private String cidade;
}
