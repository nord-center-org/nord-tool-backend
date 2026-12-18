package br.com.nord_tool_backend.repository;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/** SPEC-20 E04: leitura dos dados do titular para a exportação e o registro das exportações completas. */
public interface ExportacaoDadosRepository {
    /** Roda a query da chave para o usuário e entrega cada linha (coluna → valor) sem juntar o resultado na memória. */
    void percorrer(String chave, Long idUsuario, Consumer<Map<String, Object>> linha);
    Optional<LocalDateTime> ultimaConclusao(Long idUsuario);
    /** Grava com a hora do app (a mesma usada para conferir o limite), não com o relógio do banco. */
    void registrarConclusao(Long idUsuario, LocalDateTime agora);
}
