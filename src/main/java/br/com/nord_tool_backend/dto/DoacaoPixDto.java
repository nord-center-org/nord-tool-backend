package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Dados do Pix de contribuição (FUNC-22): a chave e o nome e a cidade do recebedor, que vão no QR Code. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DoacaoPixDto {
    private String chave;
    private String nome;
    private String cidade;
}
