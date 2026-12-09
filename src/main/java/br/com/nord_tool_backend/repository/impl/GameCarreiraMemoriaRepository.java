package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.GameCarreiraDto;
import br.com.nord_tool_backend.repository.GameCarreiraRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Somente para testar sem a tabela nova: mantém a autorização normal e é zerado ao reiniciar. */
@Repository
@Primary
@Profile("local & !docker & !railway & !production & !prod")
@ConditionalOnProperty(name = "nord-tool.games.carreira-memoria", havingValue = "true")
public class GameCarreiraMemoriaRepository implements GameCarreiraRepository {
    private final Map<String, GameCarreiraDto> carreiras = new HashMap<>();

    @Override
    public synchronized Optional<GameCarreiraDto> buscar(Long idUsuario, String jogo) {
        return Optional.ofNullable(carreiras.get(idUsuario + ":" + jogo));
    }

    @Override
    public synchronized boolean gravar(Long idUsuario, String jogo, long revisaoAnterior, GameCarreiraDto carreira) {
        String chave = idUsuario + ":" + jogo;
        GameCarreiraDto atual = carreiras.get(chave);
        if ((atual == null ? 0L : atual.getRevisao()) != revisaoAnterior) return false;
        carreiras.put(chave, carreira);
        return true;
    }
}
