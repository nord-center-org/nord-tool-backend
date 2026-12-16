package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.DiarioObraDto;
import br.com.nord_tool_backend.dto.DiarioObraEventoDto;
import br.com.nord_tool_backend.dto.DiarioObraFotoDto;
import br.com.nord_tool_backend.dto.ObraSemDiarioDto;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DiarioObraRepository {

    /** Dias da obra (mais novo primeiro); {@code busca} é o padrão do ILIKE já sem acento e minúsculo, ou null. */
    List<DiarioObraDto> listar(Long idObra, LocalDate de, LocalDate ate, String busca);

    Optional<DiarioObraDto> buscar(Long idObra, Long id);

    Optional<Long> doDia(Long idObra, LocalDate dia);

    /** Cria o dia; vazio se outra pessoa criou o mesmo dia ao mesmo tempo. */
    Optional<Long> inserir(Long idObra, LocalDate dia, String resumo, Long idUsuario);

    void alterarResumo(Long id, String resumo);

    int fechar(Long id, Long idArquivoPdf, Long idUsuario);

    /** Volta o dia para ABERTO; 0 se ele já não estava fechado (outra pessoa reabriu antes). */
    int reabrir(Long id);

    void excluir(Long id);

    List<DiarioObraFotoDto> fotos(Collection<Long> idsDiario);

    Optional<DiarioObraFotoDto> foto(Long idFoto);

    Long inserirFoto(Long idDiario, Long idArquivo, String legenda, Long idUsuario);

    void alterarFoto(Long idFoto, String legenda, int ordem);

    void excluirFoto(Long idFoto);

    /** Renumera as fotos do dia de 1 a N na ordem dos ids. */
    void ordenarFotos(Long idDiario, List<Long> idsFotos);

    /** Histórico do dia, do mais antigo ao mais novo. */
    List<DiarioObraEventoDto> eventos(Long idDiario);

    void inserirEvento(Long idDiario, String cdEvento, Long idUsuario, String motivo, Long idArquivoPdf);

    /** Obras ativas que registraram algum dia de {@code desde} até ontem e não registraram {@code hoje}. */
    List<ObraSemDiarioDto> obrasSemRegistro(LocalDate hoje, LocalDate desde);

    /** Pessoas ativas que participam de alguma fase ativa da obra. */
    List<Long> pessoasDaObra(Long idObra);
}
