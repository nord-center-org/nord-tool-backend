package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.PendenciaCanteiroDto;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PendenciaCanteiroRepository {
    /** id null = todas da obra; todas=false = abertas e as corrigidas a partir de hoje. */
    List<PendenciaCanteiroDto> listar(Long idObra, Long id, boolean todas, LocalDate hoje);

    Long inserir(Long idObra, String local, String descricao, LocalDate hoje, Long idUsuario);

    Long inserirRegistro(Long idPendencia, String situacao, Long idArquivo, String observacao, LocalDate hoje, Long idUsuario);

    void marcarCorrigida(Long id, Long idObra, LocalDate hoje);

    List<Long> arquivos(Long id, Long idObra);

    Optional<Long> arquivoDoRegistro(Long idRegistro, Long idObra);

    int excluir(Long id, Long idObra);
}
