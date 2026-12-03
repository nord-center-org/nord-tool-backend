package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.PendenciaApartamentoDto;
import br.com.nord_tool_backend.storage.ArquivoDownload;

import java.util.List;

public interface PendenciaApartamentoService {
    List<PendenciaApartamentoDto.Resumo> resumo();

    List<PendenciaApartamentoDto> registros(Long idApartamento);

    PendenciaApartamentoDto marcar(Long idApartamento, Long idTorre, String chave, String atividade, String situacao,
                                   String descricao, String nomeFoto, byte[] foto);

    ArquivoDownload foto(Long idRegistro);
}
