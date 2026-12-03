package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.DoacaoPixDto;
import br.com.nord_tool_backend.form.DoacaoPixForm;

import java.util.Optional;

public interface DoacaoPixService {

    /** O Pix de contribuição, para qualquer pessoa logada; vazio quando ninguém cadastrou. */
    Optional<DoacaoPixDto> buscar();

    /** Só administradores. Chave vazia apaga. */
    Optional<DoacaoPixDto> salvar(DoacaoPixForm form);
}
