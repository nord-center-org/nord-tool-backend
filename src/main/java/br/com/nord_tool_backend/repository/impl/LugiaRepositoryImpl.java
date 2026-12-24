package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.dto.LugiaAssistenteDto;
import br.com.nord_tool_backend.dto.LugiaConversaDto;
import br.com.nord_tool_backend.dto.LugiaMensagemDto;
import br.com.nord_tool_backend.dto.LugiaPessoaDto;
import br.com.nord_tool_backend.dto.LugiaParteDto;
import br.com.nord_tool_backend.repository.LugiaRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;

import java.sql.Types;
import java.util.List;
import java.util.Optional;

/**
 * Cada operação tem a própria transação: o chat transmite a resposta por minutos e não pode segurar uma
 * transação aberta (o pool roda com auto-commit desligado).
 */
@Repository
@Transactional
public class LugiaRepositoryImpl implements LugiaRepository {

    private static final TypeReference<List<LugiaParteDto>> PARTES = new TypeReference<List<LugiaParteDto>>() { };

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final ObjectMapper json;
    private final String qConversas;
    private final String qCriar;
    private final String qTitulo;
    private final String qSessao;
    private final String qTocar;
    private final String qDadoSensivel;
    private final String qExcluir;
    private final String qMensagens;
    private final String qMensagem;
    private final String qConfig;
    private final String qGravarConfig;
    private final String qCriarComPessoa;
    private final String qLida;
    private final String qPessoas;
    private final String qAssistentes;
    private final String qLigarAssistente;
    private final String qUsuarioApto;

    public LugiaRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries, ObjectMapper json) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.json = json;
        this.qConversas = queries.get("SPS.LUGIA.CONVERSAS");
        this.qCriar = queries.get("SPI.LUGIA.CONVERSA");
        this.qTitulo = queries.get("SPU.LUGIA.CONVERSA.TITULO");
        this.qSessao = queries.get("SPU.LUGIA.CONVERSA.SESSAO");
        this.qTocar = queries.get("SPU.LUGIA.CONVERSA.TOCAR");
        this.qDadoSensivel = queries.get("SPU.LUGIA.CONVERSA.DADO_SENSIVEL");
        this.qExcluir = queries.get("SPD.LUGIA.CONVERSA");
        this.qMensagens = queries.get("SPS.LUGIA.MENSAGENS");
        this.qMensagem = queries.get("SPI.LUGIA.MENSAGEM");
        this.qConfig = queries.get("SPS.LUGIA.CONFIGURACAO");
        this.qGravarConfig = queries.get("SPI.LUGIA.CONFIGURACAO");
        this.qCriarComPessoa = queries.get("SPI.LUGIA.CONVERSA.PESSOA");
        this.qLida = queries.get("SPU.LUGIA.CONVERSA.LIDA");
        this.qPessoas = queries.get("SPS.LUGIA.PESSOAS");
        this.qAssistentes = queries.get("SPS.LUGIA.ASSISTENTES");
        this.qLigarAssistente = queries.get("SPU.LUGIA.ASSISTENTE.USUARIO");
        this.qUsuarioApto = queries.get("SPS.LUGIA.USUARIO.APTO");
    }

    @Override
    public List<LugiaConversaDto> listarConversas(Long idUsuario) {
        return executor.executar("Erro ao listar conversas da Lugia", () -> jdbc.query(qConversas,
                new MapSqlParameterSource("idUsuario", idUsuario).addValue("id", null, Types.BIGINT),
                BeanPropertyRowMapper.newInstance(LugiaConversaDto.class)));
    }

    @Override
    public Optional<LugiaConversaDto> buscarConversa(Long idUsuario, Long idConversa) {
        return executor.executar("Erro ao buscar conversa da Lugia", () -> jdbc.query(qConversas,
                new MapSqlParameterSource("idUsuario", idUsuario).addValue("id", idConversa, Types.BIGINT),
                BeanPropertyRowMapper.newInstance(LugiaConversaDto.class)).stream().findFirst());
    }

    @Override
    public Long criarConversa(Long idUsuario, String titulo) {
        return executor.executar("Erro ao criar conversa da Lugia", () -> jdbc.queryForObject(qCriar,
                new MapSqlParameterSource("idUsuario", idUsuario).addValue("titulo", titulo), Long.class));
    }

    @Override
    public Long criarConversaComPessoa(Long idUsuario, String titulo, Long idPessoa, String assistente) {
        return executor.executar("Erro ao criar conversa com pessoa", () -> jdbc.queryForObject(qCriarComPessoa,
                new MapSqlParameterSource("idUsuario", idUsuario).addValue("titulo", titulo).addValue("idPessoa", idPessoa)
                        .addValue("assistente", assistente, Types.VARCHAR), Long.class));
    }

    @Override
    public void marcarLida(Long idConversa, Long idUsuario) {
        executor.executar("Erro ao marcar conversa como lida", () -> {
            jdbc.update(qLida, new MapSqlParameterSource("id", idConversa).addValue("idUsuario", idUsuario));
        });
    }

    @Override
    public List<LugiaPessoaDto> pessoas(Long idUsuario) {
        return executor.executar("Erro ao listar pessoas para conversar", () -> jdbc.query(qPessoas,
                new MapSqlParameterSource("idUsuario", idUsuario), BeanPropertyRowMapper.newInstance(LugiaPessoaDto.class)));
    }

    @Override
    public List<LugiaAssistenteDto> assistentes() {
        return executor.executar("Erro ao listar assistentes da Lugia", () -> jdbc.query(qAssistentes,
                new MapSqlParameterSource(), BeanPropertyRowMapper.newInstance(LugiaAssistenteDto.class)));
    }

    @Override
    public boolean ligarAssistente(String codigo, Long idUsuario) {
        return executor.executar("Erro ao ligar assistente da Lugia", () -> jdbc.update(qLigarAssistente,
                new MapSqlParameterSource("codigo", codigo).addValue("idUsuario", idUsuario, Types.BIGINT)) > 0);
    }

    @Override
    public boolean usuarioApto(Long idUsuario) {
        return executor.executar("Erro ao conferir usuário", () -> {
            Long n = jdbc.queryForObject(qUsuarioApto, new MapSqlParameterSource("idUsuario", idUsuario), Long.class);
            return n != null && n > 0;
        });
    }

    @Override
    public boolean renomear(Long idUsuario, Long idConversa, String titulo) {
        return executor.executar("Erro ao renomear conversa da Lugia", () -> jdbc.update(qTitulo,
                new MapSqlParameterSource("idUsuario", idUsuario).addValue("id", idConversa).addValue("titulo", titulo)) > 0);
    }

    @Override
    public boolean excluir(Long idUsuario, Long idConversa) {
        return executor.executar("Erro ao excluir conversa da Lugia", () -> jdbc.update(qExcluir,
                new MapSqlParameterSource("idUsuario", idUsuario).addValue("id", idConversa)) > 0);
    }

    @Override
    public void definirSessaoAgente(Long idConversa, String sessao) {
        executor.executar("Erro ao gravar sessão do agente", () -> {
            jdbc.update(qSessao, new MapSqlParameterSource("id", idConversa).addValue("sessao", sessao));
        });
    }

    @Override
    public void marcarDadoSensivel(Long idConversa) {
        executor.executar("Erro ao marcar a conversa da Lugia com dado sensível", () -> {
            jdbc.update(qDadoSensivel, new MapSqlParameterSource("id", idConversa));
        });
    }

    @Override
    public List<LugiaMensagemDto> mensagens(Long idConversa) {
        return executor.executar("Erro ao ler mensagens da Lugia", () -> jdbc.query(qMensagens,
                new MapSqlParameterSource("idConversa", idConversa), (rs, i) -> {
                    LugiaMensagemDto m = new LugiaMensagemDto(
                            rs.getString("papel"), rs.getString("provedor"), lerPartes(rs.getString("partes")), rs.getString("nativo"));
                    m.setIdAutor(rs.getObject("idAutor") == null ? null : rs.getLong("idAutor"));
                    m.setNmAutor(rs.getString("nmAutor"));
                    java.sql.Timestamp criada = rs.getTimestamp("criadaEm");
                    m.setCriadaEm(criada == null ? null : criada.toLocalDateTime());
                    m.setAssistente(rs.getString("assistente"));
                    return m;
                }));
    }

    @Override
    public void adicionarMensagem(Long idConversa, LugiaMensagemDto m, String modelo, Integer tokensEntrada, Integer tokensSaida) {
        executor.executar("Erro ao gravar mensagem da Lugia", () -> {
            jdbc.update(qMensagem, new MapSqlParameterSource("idConversa", idConversa)
                    .addValue("papel", m.getPapel())
                    .addValue("provedor", m.getProvedor())
                    .addValue("modelo", modelo)
                    .addValue("partes", escrever(m.getPartes()))
                    .addValue("nativo", m.getNativo(), Types.VARCHAR)
                    .addValue("tokensEntrada", tokensEntrada, Types.INTEGER)
                    .addValue("tokensSaida", tokensSaida, Types.INTEGER)
                    .addValue("idAutor", m.getIdAutor(), Types.BIGINT)
                    .addValue("assistente", m.getAssistente(), Types.VARCHAR));
            jdbc.update(qTocar, new MapSqlParameterSource("id", idConversa));
        });
    }

    @Override
    public Optional<String> lerConfiguracao(String chave) {
        return executor.executar("Erro ao ler configuração da Lugia", () ->
                jdbc.queryForList(qConfig, new MapSqlParameterSource("chave", chave), String.class).stream().findFirst());
    }

    @Override
    public void gravarConfiguracao(String chave, String valor) {
        executor.executar("Erro ao gravar configuração da Lugia", () -> {
            jdbc.update(qGravarConfig, new MapSqlParameterSource("chave", chave).addValue("valor", valor));
        });
    }

    private List<LugiaParteDto> lerPartes(String texto) {
        try {
            return json.readValue(texto, PARTES);
        } catch (JacksonException e) {
            throw new IllegalStateException("Partes da mensagem ilegíveis", e);
        }
    }

    private String escrever(List<LugiaParteDto> partes) {
        try {
            return json.writeValueAsString(partes);
        } catch (JacksonException e) {
            throw new IllegalStateException("Não foi possível gravar as partes da mensagem", e);
        }
    }
}
