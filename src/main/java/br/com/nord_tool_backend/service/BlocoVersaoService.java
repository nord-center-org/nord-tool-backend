package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.BlocoVersaoDto;

import java.util.List;

/**
 * Compartilhamento v2: as versões anteriores do texto do Bloco de notas. Quem pode ver o arquivo vê as versões; quem
 * pode editar restaura uma delas (a atual vira mais uma versão, então restaurar também não perde nada).
 */
public interface BlocoVersaoService {

    /** recurso: DOCUMENTO_CADERNO (id do caderno) ou ARQUIVO_BLOCO (id da planilha ou documento). */
    List<BlocoVersaoDto> listar(String recurso, Long id);

    BlocoVersaoDto abrir(Long idVersao);

    /** Devolve a nova versão atual do arquivo. */
    Integer restaurar(Long idVersao, Integer nrVersaoAtual);
}
