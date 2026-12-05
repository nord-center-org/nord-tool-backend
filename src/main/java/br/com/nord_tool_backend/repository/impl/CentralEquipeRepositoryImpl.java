package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.CentralAvatarDto;
import br.com.nord_tool_backend.dto.CentralIntegranteDto;
import br.com.nord_tool_backend.repository.CentralEquipeRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Repository
public class CentralEquipeRepositoryImpl implements CentralEquipeRepository {
    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final ObjectMapper json;
    private final String sqlListarAtivos;

    public CentralEquipeRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor,
                                       ObjectMapper json, SqlQueries queries) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.json = json;
        this.sqlListarAtivos = queries.get("SPS.CENTRAL_EQUIPE.INTEGRANTES_ATIVOS");
    }

    @Override
    public List<CentralIntegranteDto> listarAtivos() {
        return executor.executar("Erro ao carregar a Central da Equipe", () ->
                jdbc.query(sqlListarAtivos, Map.of(), this::mapearIntegrantes));
    }

    private List<CentralIntegranteDto> mapearIntegrantes(ResultSet linhas) throws SQLException {
        Map<String, CentralIntegranteDto.CentralIntegranteDtoBuilder> integrantes = new LinkedHashMap<>();
        while (linhas.next()) {
            String slug = linhas.getString("cd_slug");
            CentralIntegranteDto.CentralIntegranteDtoBuilder integrante = integrantes.get(slug);
            if (integrante == null) {
                integrante = mapearIntegrante(linhas, slug);
                integrantes.put(slug, integrante);
            }
            String estado = linhas.getString("cd_estado");
            if (estado != null) {
                integrante.avatar(mapearAvatar(linhas, estado));
            }
        }
        return integrantes.values().stream()
                .map(CentralIntegranteDto.CentralIntegranteDtoBuilder::build)
                .collect(Collectors.toList());
    }

    private CentralIntegranteDto.CentralIntegranteDtoBuilder mapearIntegrante(ResultSet linha, String slug)
            throws SQLException {
        return CentralIntegranteDto.builder()
                .slug(slug)
                .nome(linha.getString("nm_nome"))
                .sobrenome(linha.getString("nm_sobrenome"))
                .cargo(linha.getString("tx_cargo"))
                .historia(linha.getString("tx_historia"))
                .especialidades(especialidades(linha.getString("tx_especialidades")))
                .natureza(linha.getString("cd_natureza"))
                .provedor(linha.getString("nm_provedor"))
                .identificacao(linha.getString("nm_identificacao"))
                .cor(linha.getString("cd_cor"))
                .ordem(linha.getInt("nr_ordem"))
                .versao(linha.getInt("nr_versao"))
                .posicaoCena(objeto(linha.getString("tx_posicao_cena")));
    }

    private CentralAvatarDto mapearAvatar(ResultSet linha, String estado) throws SQLException {
        String hash = linha.getString("nm_hash_sha256");
        return CentralAvatarDto.builder()
                .estado(estado)
                .formato(linha.getString("cd_formato"))
                .fps(linha.getObject("nr_quadros_segundo", Integer.class))
                .duracaoMs(linha.getObject("nr_duracao_ms", Integer.class))
                .tamanhoBytes(linha.getObject("nr_bytes", Integer.class))
                .etag(hash == null ? null : "\"" + hash + "\"")
                .camadas(objeto(linha.getString("tx_camadas")))
                .build();
    }

    private List<String> especialidades(String texto) {
        JsonNode valor = lerJson(texto);
        List<String> etiquetas = new ArrayList<>();
        if (valor != null && valor.isArray()) {
            for (JsonNode etiqueta : valor) {
                if (etiqueta.isTextual()) {
                    etiquetas.add(etiqueta.textValue());
                }
            }
        }
        return List.copyOf(etiquetas);
    }

    private JsonNode objeto(String texto) {
        JsonNode valor = lerJson(texto);
        return valor != null && valor.isObject() ? valor : null;
    }

    private JsonNode lerJson(String texto) {
        if (texto == null) {
            return null;
        }
        try {
            return json.readTree(texto);
        } catch (JsonProcessingException ex) {
            // Os metadados opcionais inválidos não impedem que a interface use o fallback.
            return null;
        }
    }
}
