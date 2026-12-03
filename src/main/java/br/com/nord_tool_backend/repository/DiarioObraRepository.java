package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.DiarioObraDto;
import br.com.nord_tool_backend.dto.DiarioObraFotoDto;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DiarioObraRepository {

    List<DiarioObraDto> listar(Long idObra, LocalDate de, LocalDate ate);

    Optional<DiarioObraDto> buscar(Long idObra, Long id);

    Optional<Long> doDia(Long idObra, LocalDate dia);

    /** Cria o dia; vazio se outra pessoa criou o mesmo dia ao mesmo tempo. */
    Optional<Long> inserir(Long idObra, LocalDate dia, String resumo, Long idUsuario);

    void alterarResumo(Long id, String resumo);

    int fechar(Long id, Long idArquivoPdf, Long idUsuario);

    void reabrir(Long id);

    void excluir(Long id);

    List<DiarioObraFotoDto> fotos(Collection<Long> idsDiario);

    Optional<DiarioObraFotoDto> foto(Long idFoto);

    Long inserirFoto(Long idDiario, Long idArquivo, String legenda, Long idUsuario);

    void alterarFoto(Long idFoto, String legenda, int ordem);

    void excluirFoto(Long idFoto);
}
