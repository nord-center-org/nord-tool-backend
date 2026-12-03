package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.PendenciaApartamentoDto;

import java.util.List;
import java.util.Optional;

public interface PendenciaApartamentoRepository {
    boolean apartamentoDaObra(Long idApartamento, Long idObra);

    List<PendenciaApartamentoDto> registros(Long idObra, Long idApartamento, Long id);

    List<PendenciaApartamentoDto.Resumo> resumo(Long idObra);

    Long inserir(Long idObra, Long idApartamento, Long idTorre, String celula, String atividade, String situacao, String descricao, Long idArquivo, Long idUsuario, java.time.LocalDateTime agora);

    Optional<Long> arquivo(Long id, Long idObra);
}
