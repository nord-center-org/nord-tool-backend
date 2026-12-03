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

    /** Registra o início se for novo e cria as pendências da configuração atual; devolve quantas pendências nasceram (-1 se já existia). */
    int registrarInicio(Long idObra, Long idTorre, String pavimento, String ciclo, Long idUsuario, LocalDateTime agora);

    List<FvDto.Inicio> inicios(Long idObra);

    List<FvDto.Registro> registros(Long idObra, Long id);

    boolean nomeEmUso(Long idTorre, String pavimento, String ciclo, String nome, Long idIgnorar);

    Long inserir(Long idObra, Long idTorre, String pavimento, String ciclo, String nome, String link, String status, Long idUsuario, LocalDateTime agora);

    int alterar(Long idObra, Long id, String nome, String link, String status, Long idUsuario, LocalDateTime agora);

    int excluir(Long idObra, Long id);
}
