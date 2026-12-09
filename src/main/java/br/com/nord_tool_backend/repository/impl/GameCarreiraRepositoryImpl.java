package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.GameCarreiraDto;
import br.com.nord_tool_backend.repository.GameCarreiraRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
@RequiredArgsConstructor
@Transactional
public class GameCarreiraRepositoryImpl implements GameCarreiraRepository {
    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final SqlQueries queries;
    private final ObjectMapper mapper;

    @Override
    @Transactional(readOnly = true)
    public Optional<GameCarreiraDto> buscar(Long idUsuario, String jogo) {
        return executor.executar("Erro ao ler a carreira", () -> jdbc.query(
                queries.get("SPS.GAME.CARREIRA"), chave(idUsuario, jogo),
                (rs, row) -> ler(rs.getString("tx_estado"), rs.getLong("nr_revisao"))).stream().findFirst());
    }

    @Override
    public boolean gravar(Long idUsuario, String jogo, long revisaoAnterior, GameCarreiraDto carreira) {
        MapSqlParameterSource parametros = chave(idUsuario, jogo).addValue("estado", serializar(carreira))
                .addValue("revisao", carreira.getRevisao()).addValue("anterior", revisaoAnterior);
        String query = revisaoAnterior == 0 ? "SPI.GAME.CARREIRA" : "SPU.GAME.CARREIRA";
        return executor.executar("Erro ao salvar a carreira", () -> jdbc.update(queries.get(query), parametros)) == 1;
    }

    private static MapSqlParameterSource chave(Long idUsuario, String jogo) {
        return new MapSqlParameterSource("idUsuario", idUsuario).addValue("jogo", jogo);
    }

    private GameCarreiraDto ler(String estado, long revisao) {
        try {
            GameCarreiraDto carreira = mapper.readValue(estado, GameCarreiraDto.class);
            if (carreira.getRevisao() != revisao) throw new IllegalStateException("Revisão da carreira inconsistente");
            return carreira;
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Estado de carreira inválido", e);
        }
    }

    private String serializar(GameCarreiraDto carreira) {
        try {
            return mapper.writeValueAsString(carreira);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Não foi possível preparar a carreira", e);
        }
    }
}
