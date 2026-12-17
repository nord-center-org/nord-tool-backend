package br.com.nord_tool_backend.repository.impl;

import br.com.nord_tool_backend.domain.FiltroHistoricoControleChaves;
import br.com.nord_tool_backend.domain.ItemControleChavesConsulta;
import br.com.nord_tool_backend.domain.ObraControleChaves;
import br.com.nord_tool_backend.domain.RequisicaoChave;
import br.com.nord_tool_backend.domain.RequisicaoChaveConsulta;
import br.com.nord_tool_backend.dto.PessoaControleChavesDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.repository.ControleChavesRepository;
import br.com.nord_tool_backend.repository.jdbc.JdbcExecutor;
import br.com.nord_tool_backend.repository.jdbc.JdbcSuporte;
import br.com.nord_tool_backend.repository.jdbc.SqlQueries;
import br.com.nord_tool_backend.service.ContextoFaseService;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.namedparam.BeanPropertySqlParameterSource;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Repository
public class ControleChavesRepositoryImpl implements ControleChavesRepository {

    private static final String WHERE = " WHERE ";
    private static final String AND = " AND ";

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcExecutor executor;
    private final ContextoFaseService contexto;
    private final String qListarObras;
    private final String qFasesDaObra;
    private final String qListarPessoas;
    private final String qUsuarioAtivo;
    private final String qCargoDoUsuario;
    private final String qApartamentoNoEscopo;
    private final String qFerramentaNoEscopo;
    private final String qListarApartamentos;
    private final String qListarFerramentas;
    private final String qContarEmCampo;
    private final String qContarNoQuadro;
    private final String qContarEntregues;
    private final String qSelecionarRetirada;
    private final String qFromRetirada;
    private final String qEscopoRetirada;
    private final String qFiltroHistorico;
    private final String qPaginaHistorico;
    private final String qOrdemAbertas;
    private final String qFiltroPorId;
    private final String qFiltroAbertaPorCodigo;
    private final String qFiltroItemEmCampo;
    private final String qFiltroAtrasadas;
    private final String qProximoId;
    private final String qInserir;
    private final String qReceber;
    private final String qCancelar;
    private final String qMarcarAviso;

    public ControleChavesRepositoryImpl(NamedParameterJdbcTemplate jdbc, JdbcExecutor executor, SqlQueries queries,
                                        ContextoFaseService contexto) {
        this.jdbc = jdbc;
        this.executor = executor;
        this.contexto = contexto;
        this.qListarObras = queries.get("SPS.CONTROLE_CHAVES.LISTAR_OBRAS");
        this.qFasesDaObra = queries.get("SPS.CONTROLE_CHAVES.FASES_DA_OBRA");
        this.qListarPessoas = queries.get("SPS.CONTROLE_CHAVES.LISTAR_PESSOAS");
        this.qUsuarioAtivo = queries.get("SPS.CONTROLE_CHAVES.USUARIO_ATIVO");
        this.qCargoDoUsuario = queries.get("SPS.CONTROLE_CHAVES.CARGO_DO_USUARIO");
        this.qApartamentoNoEscopo = queries.get("SPS.CONTROLE_CHAVES.APARTAMENTO_NO_ESCOPO");
        this.qFerramentaNoEscopo = queries.get("SPS.CONTROLE_CHAVES.FERRAMENTA_NO_ESCOPO");
        this.qListarApartamentos = queries.get("SPS.CONTROLE_CHAVES.LISTAR_APARTAMENTOS");
        this.qListarFerramentas = queries.get("SPS.CONTROLE_CHAVES.LISTAR_FERRAMENTAS");
        this.qContarEmCampo = queries.get("SPS.CONTROLE_CHAVES.COUNT_EM_CAMPO");
        this.qContarNoQuadro = queries.get("SPS.CONTROLE_CHAVES.COUNT_NO_QUADRO");
        this.qContarEntregues = queries.get("SPS.CONTROLE_CHAVES.COUNT_ENTREGUES");
        this.qSelecionarRetirada = queries.get("SPS.CONTROLE_CHAVES.RETIRADA_COLUNAS");
        this.qFromRetirada = queries.get("SPS.CONTROLE_CHAVES.RETIRADA_FROM");
        this.qEscopoRetirada = queries.get("SPS.CONTROLE_CHAVES.RETIRADA_ESCOPO");
        this.qFiltroHistorico = queries.get("SPS.CONTROLE_CHAVES.HISTORICO_FILTRO");
        this.qPaginaHistorico = queries.get("SPS.CONTROLE_CHAVES.HISTORICO_PAGINA");
        this.qOrdemAbertas = queries.get("SPS.CONTROLE_CHAVES.ABERTAS_ORDEM");
        this.qFiltroPorId = queries.get("SPS.CONTROLE_CHAVES.FILTRO_POR_ID");
        this.qFiltroAbertaPorCodigo = queries.get("SPS.CONTROLE_CHAVES.FILTRO_ABERTA_POR_CODIGO");
        this.qFiltroItemEmCampo = queries.get("SPS.CONTROLE_CHAVES.FILTRO_ITEM_EM_CAMPO");
        this.qFiltroAtrasadas = queries.get("SPS.CONTROLE_CHAVES.FILTRO_ATRASADAS_SEM_AVISO");
        this.qProximoId = queries.get("SPS.CONTROLE_CHAVES.PROXIMO_ID");
        this.qInserir = queries.get("SPI.CONTROLE_CHAVES.INSERIR");
        this.qReceber = queries.get("SPU.CONTROLE_CHAVES.RECEBER");
        this.qCancelar = queries.get("SPU.CONTROLE_CHAVES.CANCELAR");
        this.qMarcarAviso = queries.get("SPU.CONTROLE_CHAVES.MARCAR_AVISO_ATRASO");
    }

    @Override
    public List<ObraControleChaves> listarObras() {
        return executor.executar("Listar obras do controle de chaves", () ->
                jdbc.query(qListarObras, escopo(), BeanPropertyRowMapper.newInstance(ObraControleChaves.class)));
    }

    @Override
    public List<Long> fasesDaObra(String idObra) {
        return executor.executar("Resolver obra do controle de chaves", () ->
                jdbc.queryForList(qFasesDaObra, escopo().addValue("idObra", idObra), Long.class));
    }

    @Override
    public List<PessoaControleChavesDto> listarPessoas() {
        return executor.executar("Listar pessoas do controle de chaves", () ->
                jdbc.query(qListarPessoas, BeanPropertyRowMapper.newInstance(PessoaControleChavesDto.class)));
    }

    @Override
    public boolean itemNoEscopo(Long idApartamento, Long idFerramenta) {
        return executor.executar("Conferir item da retirada", () -> {
            String sql = idApartamento != null ? qApartamentoNoEscopo : qFerramentaNoEscopo;
            Long n = jdbc.queryForObject(sql, escopo().addValue("id", idApartamento != null ? idApartamento : idFerramenta), Long.class);
            return n != null && n > 0;
        });
    }

    @Override
    public boolean usuarioAtivo(Long idUsuario) {
        return executor.executar("Conferir usuário", () -> {
            Long n = jdbc.queryForObject(qUsuarioAtivo, new MapSqlParameterSource("id", idUsuario), Long.class);
            return n != null && n > 0;
        });
    }

    @Override
    public Optional<Long> cargoDoUsuario(Long idUsuario) {
        return executor.executar("Conferir cargo do usuário", () ->
                jdbc.queryForList(qCargoDoUsuario, new MapSqlParameterSource("id", idUsuario), Long.class)
                        .stream().filter(java.util.Objects::nonNull).findFirst());
    }

    @Override
    public List<ItemControleChavesConsulta> listarApartamentos(String buscaLike, String grupo, List<Long> fasesObra, int limite, long offset) {
        MapSqlParameterSource params = pagina(obra(escopo(), fasesObra).addValue("busca", buscaLike).addValue("grupo", grupo), limite, offset);
        return executor.executar("Listar apartamentos do controle de chaves", () ->
                jdbc.query(qListarApartamentos, params,
                        BeanPropertyRowMapper.newInstance(ItemControleChavesConsulta.class)));
    }

    @Override
    public List<ItemControleChavesConsulta> listarFerramentas(String buscaLike, List<Long> fasesObra, int limite, long offset) {
        return executor.executar("Listar ferramentas do controle de chaves", () ->
                jdbc.query(qListarFerramentas, pagina(obra(escopo(), fasesObra).addValue("busca", buscaLike), limite, offset),
                        BeanPropertyRowMapper.newInstance(ItemControleChavesConsulta.class)));
    }

    @Override
    public long contarChavesEmCampo(List<Long> fasesObra) {
        return contar("Contar chaves em campo", qContarEmCampo, fasesObra);
    }

    @Override
    public long contarChavesNoQuadro(List<Long> fasesObra) {
        return contar("Contar chaves no quadro", qContarNoQuadro, fasesObra);
    }

    @Override
    public long contarChavesEntregues(List<Long> fasesObra) {
        return contar("Contar chaves entregues", qContarEntregues, fasesObra);
    }

    @Override
    public List<RequisicaoChaveConsulta> listarAbertas(List<Long> fasesObra, int limite) {
        FiltroHistoricoControleChaves filtro = FiltroHistoricoControleChaves.builder()
                .busca("").status("ABERTO").fasesObra(fasesObra)
                .de(LocalDateTime.of(1900, 1, 1, 0, 0)).ate(LocalDateTime.of(3000, 1, 1, 0, 0))
                .limite(limite).build();
        String sql = qSelecionarRetirada + " " + qFromRetirada + WHERE + qEscopoRetirada + AND + qFiltroHistorico + " " + qOrdemAbertas;
        return executor.executar("Listar retiradas em aberto", () ->
                jdbc.query(sql, parametros(filtro), BeanPropertyRowMapper.newInstance(RequisicaoChaveConsulta.class)));
    }

    @Override
    public List<RequisicaoChaveConsulta> listarHistorico(FiltroHistoricoControleChaves filtro) {
        String sql = qSelecionarRetirada + " " + qFromRetirada + WHERE + qEscopoRetirada + AND + qFiltroHistorico + " " + qPaginaHistorico;
        return executor.executar("Listar histórico do controle de chaves", () ->
                jdbc.query(sql, parametros(filtro), BeanPropertyRowMapper.newInstance(RequisicaoChaveConsulta.class)));
    }

    @Override
    public long contarHistorico(FiltroHistoricoControleChaves filtro) {
        String sql = "SELECT COUNT(*) " + qFromRetirada + WHERE + qEscopoRetirada + AND + qFiltroHistorico;
        return executor.executar("Contar histórico do controle de chaves", () -> {
            Long n = jdbc.queryForObject(sql, parametros(filtro), Long.class);
            return n == null ? 0L : n;
        });
    }

    @Override
    public RequisicaoChaveConsulta buscarPorId(Long idRequisicao) {
        String sql = qSelecionarRetirada + " " + qFromRetirada + WHERE + qEscopoRetirada + AND + qFiltroPorId;
        return executor.executar("Buscar requisição de chave", () ->
                jdbc.queryForObject(sql, escopo().addValue("idRequisicao", idRequisicao),
                        BeanPropertyRowMapper.newInstance(RequisicaoChaveConsulta.class)));
    }

    @Override
    public Optional<RequisicaoChaveConsulta> buscarAbertaPorCodigo(String codigo, Long numero) {
        String sql = qSelecionarRetirada + " " + qFromRetirada + WHERE + qEscopoRetirada + AND + qFiltroAbertaPorCodigo;
        MapSqlParameterSource params = escopo().addValue("codigo", codigo).addValue("numero", numero == null ? 0L : numero);
        return executor.executar("Buscar retirada pelo código", () ->
                jdbc.query(sql, params, BeanPropertyRowMapper.newInstance(RequisicaoChaveConsulta.class)).stream().findFirst());
    }

    @Override
    public Optional<RequisicaoChaveConsulta> itemEmCampo(Long idApartamento, Long idFerramenta) {
        String sql = qSelecionarRetirada + " " + qFromRetirada + WHERE + qFiltroItemEmCampo;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("idApartamento", idApartamento == null ? 0L : idApartamento)
                .addValue("idFerramenta", idFerramenta == null ? 0L : idFerramenta);
        return executor.executar("Conferir se o item já está em campo", () ->
                jdbc.query(sql, params, BeanPropertyRowMapper.newInstance(RequisicaoChaveConsulta.class)).stream().findFirst());
    }

    @Override
    public Long proximoIdRequisicao() {
        return executor.executar("Reservar número da retirada", () ->
                jdbc.queryForObject(qProximoId, new MapSqlParameterSource(), Long.class));
    }

    @Override
    public Long criarRetirada(RequisicaoChave requisicaoChave) {
        return executor.executar("Criar retirada de chave", () ->
                JdbcSuporte.inserir(jdbc, qInserir, new BeanPropertySqlParameterSource(requisicaoChave), "id_requisicao"));
    }

    @Override
    public void receberRetirada(Long idRequisicao, Long idUserRecebimento, Long idUserDevolucao, LocalDateTime dtRecebimento,
                                String nmStatusRequisicao) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("idRequisicao", idRequisicao)
                .addValue("idUserRecebimento", idUserRecebimento)
                .addValue("idUserDevolucao", idUserDevolucao, java.sql.Types.BIGINT)
                .addValue("dtRecebimento", dtRecebimento)
                .addValue("nmStatusRequisicao", nmStatusRequisicao);
        executor.executar("Receber retirada de chave", () -> {
            if (jdbc.update(qReceber, params) == 0) {
                throw new EntradaInvalidaException("A retirada não existe ou não está aberta para recebimento");
            }
        });
    }

    @Override
    public void cancelarRetirada(Long idRequisicao, Long idUsuarioCancelamento, LocalDateTime dtCancelamento, String txMotivo) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("idRequisicao", idRequisicao)
                .addValue("idUsuarioCancelamento", idUsuarioCancelamento)
                .addValue("dtCancelamento", dtCancelamento)
                .addValue("txMotivoCancelamento", txMotivo);
        executor.executar("Cancelar retirada de chave", () -> {
            if (jdbc.update(qCancelar, params) == 0) {
                throw new EntradaInvalidaException("Só uma retirada em campo pode ser cancelada");
            }
        });
    }

    @Override
    public List<RequisicaoChaveConsulta> listarAtrasadasSemAviso(LocalDateTime agora) {
        String sql = qSelecionarRetirada + " " + qFromRetirada + WHERE + qFiltroAtrasadas;
        return executor.executar("Listar retiradas atrasadas", () ->
                jdbc.query(sql, new MapSqlParameterSource("agora", agora), BeanPropertyRowMapper.newInstance(RequisicaoChaveConsulta.class)));
    }

    @Override
    public boolean marcarAvisoAtraso(Long idRequisicao, LocalDateTime dtAviso) {
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("idRequisicao", idRequisicao).addValue("dtAviso", dtAviso);
        return executor.executar("Marcar aviso de atraso", () -> jdbc.update(qMarcarAviso, params) > 0);
    }

    private MapSqlParameterSource escopo() {
        return contexto.escopo().aplicar(new MapSqlParameterSource());
    }

    private static MapSqlParameterSource obra(MapSqlParameterSource params, List<Long> fasesObra) {
        boolean filtrar = fasesObra != null && !fasesObra.isEmpty();
        String csv = filtrar ? fasesObra.stream().map(String::valueOf).collect(Collectors.joining(",")) : "";
        return params.addValue("filtrarObra", filtrar).addValue("fasesObraCsv", csv);
    }

    private static MapSqlParameterSource pagina(MapSqlParameterSource params, int limite, long offset) {
        return params.addValue("limite", limite).addValue("offset", offset);
    }

    private MapSqlParameterSource parametros(FiltroHistoricoControleChaves filtro) {
        return pagina(obra(escopo(), filtro.getFasesObra()), filtro.getLimite(), filtro.getOffset())
                .addValue("busca", filtro.getBusca() == null ? "" : filtro.getBusca())
                .addValue("status", filtro.getStatus() == null ? "" : filtro.getStatus())
                .addValue("de", filtro.getDe())
                .addValue("ate", filtro.getAte())
                .addValue("idApartamento", idOuZero(filtro.getIdApartamentoVistoria()))
                .addValue("idFerramenta", idOuZero(filtro.getIdFerramenta()))
                .addValue("idRetirante", idOuZero(filtro.getIdUserRetirada()));
    }

    private static long idOuZero(Long id) {
        return id == null ? 0L : id;
    }

    private long contar(String operacao, String sql, List<Long> fasesObra) {
        return executor.executar(operacao, () -> {
            Long n = jdbc.queryForObject(sql, obra(escopo(), fasesObra), Long.class);
            return n == null ? 0L : n;
        });
    }
}
