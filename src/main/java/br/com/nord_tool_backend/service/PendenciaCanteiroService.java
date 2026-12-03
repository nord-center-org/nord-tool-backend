package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.PendenciaCanteiroDto;
import br.com.nord_tool_backend.storage.ArquivoDownload;

import java.util.List;

public interface PendenciaCanteiroService {
    List<PendenciaCanteiroDto> listar(boolean todas);

    PendenciaCanteiroDto criar(String local, String descricao, String nomeFoto, byte[] foto);

    PendenciaCanteiroDto revisar(Long id, String situacao, String observacao, String nomeFoto, byte[] foto);

    void excluir(Long id);

    ArquivoDownload foto(Long idRegistro);
}
