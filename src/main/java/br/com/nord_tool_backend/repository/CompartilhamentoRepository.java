package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.AlvosCompartilhamentoDto;
import br.com.nord_tool_backend.dto.CompartilhamentoDto;
import br.com.nord_tool_backend.dto.CompartilhamentoHistoricoDto;

import java.util.List;
import java.util.Optional;

/** Compartilhamento genérico de arquivos (tabela arquivo_compartilhamento). */
public interface CompartilhamentoRepository {

    /** Maior nível (VER ou EDITAR) da pessoa no recurso, por pessoa, equipe ou obra; vazio = sem acesso. */
    Optional<String> nivel(String recurso, Long id, Long idUsuario);

    List<CompartilhamentoDto> listar(String recurso, Long id);

    Optional<String> nivelDoAlvo(String recurso, Long id, String alcance, Long alvo);

    void definir(String recurso, Long id, String alcance, Long alvo, String nivel, Long autor);

    int remover(String recurso, Long id, String alcance, Long alvo);

    void removerDoRecurso(String recurso, Long id);

    void registrarHistorico(String recurso, Long id, String alcance, Long alvo, String nmAlvo, String antes, String depois, Long autor);

    List<CompartilhamentoHistoricoDto> historico(String recurso, Long id);

    /** Nome do alvo, se ele existe (pessoa ativa, equipe, obra ativa). */
    Optional<String> nomeDoAlvo(String alcance, Long alvo);

    Optional<String> nomeDoUsuario(Long id);

    List<AlvosCompartilhamentoDto.ObraAlvoDto> obrasDoUsuario(Long idUsuario);
}
