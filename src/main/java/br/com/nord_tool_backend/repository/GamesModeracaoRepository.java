package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.GamesBanimentoDto;
import br.com.nord_tool_backend.dto.GamesDenunciaDto;
import br.com.nord_tool_backend.dto.GamesRecursoDto;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface GamesModeracaoRepository {
    /** Falso quando já existe denúncia aberta da mesma pessoa contra a mesma pessoa no mesmo local. */
    boolean denunciar(Long denunciante, Long denunciado, String local, String sala, String motivo, String detalhe, LocalDateTime agora);
    List<GamesDenunciaDto> denunciasAbertas(LocalDateTime desde, int limitePrioridade);
    Optional<GamesDenunciaDto> denunciaAberta(Long id);
    boolean revisar(Long id, String situacao, Long revisor, LocalDateTime agora);
    long banir(Long usuario, LocalDateTime inicio, LocalDateTime fim, String motivo, Long denuncia, Long autor);
    Optional<GamesBanimentoDto> banimentoVigente(Long usuario, LocalDateTime agora);
    Optional<Long> titularDoBanimentoVigente(Long id, LocalDateTime agora);
    /** Não revoga o banimento do próprio autor da revogação. */
    boolean revogar(Long id, Long autor, LocalDateTime agora);
    /** Falso quando o banimento não é da pessoa, já acabou ou já tem recurso. */
    boolean recorrer(Long banimento, Long usuario, String texto, LocalDateTime agora);
    List<GamesRecursoDto> recursosAbertos();
    Optional<GamesRecursoDto> recursoAberto(Long id);
    boolean decidirRecurso(Long id, String situacao, String resposta, Long revisor, LocalDateTime agora);
}
