package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.FvDto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public interface FvRepository {
    /** Ciclo → FVs na ordem. */
    Map<String, List<String>> config(Long idObra);

    void substituirConfig(Long idObra, String ciclo, List<String> fvs, Long idUsuario, LocalDateTime agora);

    boolean torreDaObra(Long idObra, Long idTorre);

    /**
     * Registra o início se for novo e, com {@code gerarPendencias}, cria as pendências da configuração atual (com a linha
     * "criada" no histórico); devolve quantas pendências nasceram (0 quando gravado sem pendências, -1 se já existia).
     */
    int registrarInicio(Long idObra, Long idTorre, String pavimento, String ciclo, Long idUsuario, LocalDateTime agora, boolean gerarPendencias);

    List<FvDto.Inicio> inicios(Long idObra);

    List<FvDto.Registro> registros(Long idObra, Long id);

    boolean nomeEmUso(Long idTorre, String pavimento, String ciclo, String nome, Long idIgnorar);

    /** FV manual ({@code idOrigem} vazio) ou reinspeção ({@code idOrigem} = FV original da cadeia). */
    Long inserir(Long idObra, Long idTorre, String pavimento, String ciclo, String nome, String link, String status, Long idOrigem, Long idUsuario,
                 LocalDateTime agora);

    int alterar(Long idObra, Long id, String nome, String link, String status, Long idUsuario, LocalDateTime agora);

    int excluir(Long idObra, Long id);

    /** Uma linha no histórico da FV. */
    void registrarEvento(Long idFv, String evento, String de, String para, String link, String observacao, Long idUsuario, LocalDateTime agora);

    List<FvDto.Evento> historico(Long idObra, Long idFv);

    /** Status das reinspeções já abertas a partir da FV original, na ordem em que foram abertas. */
    List<String> statusDasReinspecoes(Long idObra, Long idOrigem);
}
