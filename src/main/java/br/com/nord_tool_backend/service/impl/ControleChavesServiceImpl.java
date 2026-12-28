package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.FiltroHistoricoControleChaves;
import br.com.nord_tool_backend.domain.ItemControleChavesConsulta;
import br.com.nord_tool_backend.domain.ObraControleChaves;
import br.com.nord_tool_backend.domain.RequisicaoChave;
import br.com.nord_tool_backend.domain.RequisicaoChaveConsulta;
import br.com.nord_tool_backend.domain.enums.StatusRequisicaoChaveEnum;
import br.com.nord_tool_backend.domain.enums.TipoItemControleChavesEnum;
import br.com.nord_tool_backend.dto.ApartamentoControleChavesDto;
import br.com.nord_tool_backend.dto.ConfiguracaoControleChavesDto;
import br.com.nord_tool_backend.dto.DashboardControleChavesDto;
import br.com.nord_tool_backend.dto.FerramentaControleChavesDto;
import br.com.nord_tool_backend.dto.ObraControleChavesDto;
import br.com.nord_tool_backend.dto.PaginaRetiradasControleChavesDto;
import br.com.nord_tool_backend.dto.PessoaControleChavesDto;
import br.com.nord_tool_backend.dto.PessoaEmCampoControleChavesDto;
import br.com.nord_tool_backend.dto.RetiradaControleChavesDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.CancelamentoControleChavesForm;
import br.com.nord_tool_backend.form.ConfiguracaoControleChavesForm;
import br.com.nord_tool_backend.form.ConsultaHistoricoControleChavesForm;
import br.com.nord_tool_backend.form.NovaRetiradaControleChavesForm;
import br.com.nord_tool_backend.form.NovaRetiradaLoteControleChavesForm;
import br.com.nord_tool_backend.form.RecebimentoControleChavesForm;
import br.com.nord_tool_backend.form.RecebimentoLoteControleChavesForm;
import br.com.nord_tool_backend.repository.ConfiguracaoSistemaRepository;
import br.com.nord_tool_backend.repository.ControleChavesRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.ControleChavesService;
import br.com.nord_tool_backend.service.NotificacaoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ControleChavesServiceImpl implements ControleChavesService {

    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    static final String CHAVE_CARGOS_LIBERADORES = "CONTROLE_CHAVES_CARGOS_LIBERADORES";
    static final int MAX_POR_PAGINA = 100;
    static final int MAX_ABERTAS = 200;
    static final int MAX_LOTE_RETIRADA = 50;
    static final int MAX_LOTE_RECEBIMENTO = 100;
    private static final int QUANTIDADE_POR_PAGINA_PADRAO = 20;
    private static final int HORAS_TOLERANCIA_PREVISAO = 24;
    private static final LocalDateTime INICIO_DOS_TEMPOS = LocalDateTime.of(1900, 1, 1, 0, 0);
    private static final LocalDateTime FIM_DOS_TEMPOS = LocalDateTime.of(3000, 1, 1, 0, 0);
    private static final Set<String> STATUS_ENTREGUE = new LinkedHashSet<>(Arrays.asList("APROVADO", "APROVADO DAT"));
    private static final Set<String> GRUPOS_APARTAMENTO = new LinkedHashSet<>(Arrays.asList("QUADRO", "ENTREGUE"));
    private static final Pattern PADRAO_CODIGO = Pattern.compile("^(?:RET-\\d{4}-)?0*(\\d{1,12})$");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DIA_HORA = DateTimeFormatter.ofPattern("dd/MM 'às' HH:mm");
    private static final String PREFIXO_QR = "CHAVE:";

    private final ControleChavesRepository controleChavesRepository;
    private final AutorizacaoService autorizacao;
    private final ConfiguracaoSistemaRepository configuracaoSistemaRepository;
    private final NotificacaoService notificacaoService;
    private final Clock clock;

    // ---------------------------------------------------------------- consultas

    @Override
    @Transactional(readOnly = true)
    public List<PessoaControleChavesDto> listarPessoas() {
        autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.LEITURA);
        return controleChavesRepository.listarPessoas();
    }

    /** P1-02: as obras são as fases cadastradas (Nord 1, Nord 2, Energy...), não prefixos escritos no código. */
    @Override
    @Transactional(readOnly = true)
    public List<ObraControleChavesDto> listarObras() {
        autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.LEITURA);
        List<ObraControleChaves> fases = controleChavesRepository.listarObras();
        boolean variasObras = fases.stream().map(ObraControleChaves::getIdObra).filter(Objects::nonNull).distinct().count() > 1;
        return fases.stream()
                .map(fase -> ObraControleChavesDto.builder()
                        .idObra(String.valueOf(fase.getIdFase()))
                        .nmObra(rotuloObra(fase, variasObras))
                        .build())
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApartamentoControleChavesDto> listarApartamentos(String nmBusca, String idObra, String grupo, int nrQuantidadePorPagina,
                                                                 int nrPagina) {
        autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.LEITURA);
        return controleChavesRepository.listarApartamentos(padraoBusca(nmBusca), grupoApartamentos(grupo), fasesDaObra(idObra),
                        quantidadePorPagina(nrQuantidadePorPagina), offset(nrQuantidadePorPagina, nrPagina)).stream()
                .map(item -> ApartamentoControleChavesDto.builder()
                        .idApartamentoVistoria(item.getId())
                        .nmApartamentoVistoria(item.getNome())
                        .inEmCampo(item.getCdRetiradaAberta() != null)
                        .inEntregue(entregue(item))
                        .cdCodigoRetirada(item.getCdRetiradaAberta())
                        .nmPessoaRetirante(item.getNmPessoaRetirante())
                        .dtRetirada(iso(item.getDtRetiradaAberta()))
                        .build())
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<FerramentaControleChavesDto> listarFerramentas(String nmBusca, String idObra, int nrQuantidadePorPagina, int nrPagina) {
        autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.LEITURA);
        return controleChavesRepository.listarFerramentas(padraoBusca(nmBusca), fasesDaObra(idObra),
                        quantidadePorPagina(nrQuantidadePorPagina), offset(nrQuantidadePorPagina, nrPagina)).stream()
                .map(item -> FerramentaControleChavesDto.builder()
                        .idFerramenta(item.getId())
                        .nmFerramenta(item.getNome())
                        .inEmCampo(item.getCdRetiradaAberta() != null)
                        .cdCodigoRetirada(item.getCdRetiradaAberta())
                        .nmPessoaRetirante(item.getNmPessoaRetirante())
                        .dtRetirada(iso(item.getDtRetiradaAberta()))
                        .build())
                .collect(Collectors.toList());
    }

    /** P1-04 a P1-07 e P1-12: números contados no banco, no escopo e na obra; lista de abertas da mais antiga. */
    @Override
    @Transactional(readOnly = true)
    public DashboardControleChavesDto buscarDashboard(int nrLimiteAbertas, String idObra) {
        autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.LEITURA);
        List<Long> fases = fasesDaObra(idObra);
        int limite = nrLimiteAbertas > 0 ? Math.min(nrLimiteAbertas, MAX_ABERTAS) : MAX_ABERTAS;
        List<RetiradaControleChavesDto> abertas = controleChavesRepository.listarAbertas(fases, limite).stream()
                .map(this::converterSeguro)
                .collect(Collectors.toList());
        return DashboardControleChavesDto.builder()
                .qtChavesEmCampo(controleChavesRepository.contarChavesEmCampo(fases))
                .qtChavesNoQuadro(controleChavesRepository.contarChavesNoQuadro(fases))
                .qtChavesEntregues(controleChavesRepository.contarChavesEntregues(fases))
                .retiradasAbertas(abertas)
                .porPessoa(agruparPorPessoa(abertas))
                .idObraAplicada(fases == null ? null : idObra.trim())
                .build();
    }

    /** P1-14, P1-30 e P1-32: filtros e página no banco, com o total para "Página X de Y". */
    @Override
    @Transactional(readOnly = true)
    public PaginaRetiradasControleChavesDto listarHistorico(ConsultaHistoricoControleChavesForm consulta) {
        autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.LEITURA);
        ConsultaHistoricoControleChavesForm c = consulta == null ? new ConsultaHistoricoControleChavesForm() : consulta;
        if (c.getDe() != null && c.getAte() != null && c.getDe().isAfter(c.getAte())) {
            throw new EntradaInvalidaException("A data inicial precisa ser igual ou anterior à data final");
        }
        int limite = quantidadePorPagina(c.getLimite());
        int pagina = Math.max(0, c.getPagina());
        FiltroHistoricoControleChaves filtro = FiltroHistoricoControleChaves.builder()
                .busca(padraoBusca(c.getBusca()))
                .status(textoVazio(c.getStatus()) ? "" : validarStatus(c.getStatus()).name())
                .fasesObra(fasesDaObra(c.getIdObra()))
                .de(c.getDe() == null ? INICIO_DOS_TEMPOS : c.getDe().atStartOfDay())
                .ate(c.getAte() == null ? FIM_DOS_TEMPOS : c.getAte().plusDays(1).atStartOfDay())
                .idApartamentoVistoria(c.getIdApartamentoVistoria())
                .idFerramenta(c.getIdFerramenta())
                .idUserRetirada(c.getIdUserRetirada())
                .limite(limite)
                .offset((long) pagina * limite)
                .build();
        List<RetiradaControleChavesDto> itens = controleChavesRepository.listarHistorico(filtro).stream()
                .map(this::converterSeguro)
                .collect(Collectors.toList());
        return PaginaRetiradasControleChavesDto.builder()
                .itens(itens)
                .total(controleChavesRepository.contarHistorico(filtro))
                .pagina(pagina)
                .limite(limite)
                .build();
    }

    /** P1-23: aceita RET-2026-000123, só o número (123) ou a etiqueta do apartamento (CHAVE:N1-01-0101). */
    @Override
    @Transactional(readOnly = true)
    public RetiradaControleChavesDto buscarAbertaPorCodigo(String codigo) {
        autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.LEITURA);
        String normalizado = normalizarCodigo(codigo);
        if (normalizado.isEmpty()) {
            throw new EntradaInvalidaException("Digite ou leia o código da retirada");
        }
        Long numero = numeroDoCodigo(normalizado);
        return controleChavesRepository.buscarAbertaPorCodigo(normalizado, numero)
                .map(this::converterSeguro)
                .orElseThrow(() -> new NaoEncontradoException("Nenhuma chave em campo com o código " + normalizado));
    }

    // ---------------------------------------------------------------- retirada

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RetiradaControleChavesDto criarRetirada(NovaRetiradaControleChavesForm novaRetiradaControleChavesForm) {
        UsuarioAutenticado logado = autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.ESCRITA);
        exigirPodeLiberar(logado);
        NovaRetiradaControleChavesForm form = novaRetiradaControleChavesForm;
        if (form == null || !idValido(form.getIdUserRetirada())) {
            throw new EntradaInvalidaException("Informe quem está retirando");
        }
        // Grava o tipo normalizado (APARTAMENTO/FERRAMENTA): o front só conhece esses valores.
        form.setNmTipoItem(validarItemRetirada(form).name());
        if (!controleChavesRepository.itemNoEscopo(form.getIdApartamentoVistoria(), form.getIdFerramenta())) {
            throw new EntradaInvalidaException("O item escolhido não pertence às suas fases");
        }
        exigirUsuarioAtivo(form.getIdUserRetirada(), "Quem retira precisa ser um usuário ativo");
        LocalDateTime agora = agora();
        validarPrevisao(form.getDtPrevisaoDevolucao(), agora);
        exigirItemLivre(form.getIdApartamentoVistoria(), form.getIdFerramenta());

        RequisicaoChave requisicaoChave = form.converterToDomain();
        requisicaoChave.setDsMotivo(textoOuNulo(form.getDsMotivo()));
        Long idCriado = gravarRetirada(requisicaoChave, logado, agora, false, null);
        return converterSeguro(controleChavesRepository.buscarPorId(idCriado));
    }

    /** P1-20: várias chaves para a mesma pessoa num registro só (mesmo lote, um código por chave). */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<RetiradaControleChavesDto> criarRetiradaLote(NovaRetiradaLoteControleChavesForm form) {
        UsuarioAutenticado logado = autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.ESCRITA);
        exigirPodeLiberar(logado);
        if (form == null || !idValido(form.getIdUserRetirada())) {
            throw new EntradaInvalidaException("Informe quem está retirando");
        }
        TipoItemControleChavesEnum tipo = tipoItem(form.getNmTipoItem());
        List<Long> ids = idsValidos(form.getIdsItem());
        if (ids.isEmpty()) {
            throw new EntradaInvalidaException("Escolha ao menos uma chave");
        }
        if (ids.size() > MAX_LOTE_RETIRADA) {
            throw new EntradaInvalidaException("Escolha no máximo " + MAX_LOTE_RETIRADA + " chaves por vez");
        }
        exigirUsuarioAtivo(form.getIdUserRetirada(), "Quem retira precisa ser um usuário ativo");
        LocalDateTime agora = agora();
        validarPrevisao(form.getDtPrevisaoDevolucao(), agora);
        boolean apartamento = tipo == TipoItemControleChavesEnum.APARTAMENTO;
        for (Long id : ids) {
            Long idApartamento = apartamento ? id : null;
            Long idFerramenta = apartamento ? null : id;
            if (!controleChavesRepository.itemNoEscopo(idApartamento, idFerramenta)) {
                throw new EntradaInvalidaException("Um dos itens escolhidos não pertence às suas fases");
            }
            exigirItemLivre(idApartamento, idFerramenta);
        }

        String cdLote = null;
        List<RetiradaControleChavesDto> criadas = new ArrayList<>();
        for (Long id : ids) {
            RequisicaoChave requisicao = RequisicaoChave.builder()
                    .cdTipoItemRequisicao(tipo.name())
                    .idApartamentoVistoria(apartamento ? id : null)
                    .idFerramenta(apartamento ? null : id)
                    .idUserRetirada(form.getIdUserRetirada())
                    .dtPrevisaoDevolucao(form.getDtPrevisaoDevolucao())
                    .dsMotivo(textoOuNulo(form.getDsMotivo()))
                    .build();
            Long idCriado = gravarRetirada(requisicao, logado, agora, true, cdLote);
            if (cdLote == null) {
                cdLote = requisicao.getCdLoteRetirada();
            }
            criadas.add(converterSeguro(controleChavesRepository.buscarPorId(idCriado)));
        }
        return criadas;
    }

    // ---------------------------------------------------------------- devolução e cancelamento

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RetiradaControleChavesDto receberRetirada(Long idRequisicao, RecebimentoControleChavesForm recebimentoControleChavesForm) {
        UsuarioAutenticado logado = autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.ESCRITA);
        Long idDevolucao = recebimentoControleChavesForm == null ? null : recebimentoControleChavesForm.getIdUserDevolucao();
        return receberUma(idRequisicao, idDevolucao, logado.getId(), agora());
    }

    /** P1-24: devolução de várias chaves de uma vez (tudo ou nada). */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<RetiradaControleChavesDto> receberRetiradaLote(RecebimentoLoteControleChavesForm form) {
        UsuarioAutenticado logado = autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.ESCRITA);
        List<Long> ids = form == null ? Collections.emptyList() : idsValidos(form.getIdsRequisicao());
        if (ids.isEmpty()) {
            throw new EntradaInvalidaException("Selecione ao menos uma retirada");
        }
        if (ids.size() > MAX_LOTE_RECEBIMENTO) {
            throw new EntradaInvalidaException("Receba no máximo " + MAX_LOTE_RECEBIMENTO + " retiradas por vez");
        }
        LocalDateTime agora = agora();
        List<RetiradaControleChavesDto> recebidas = new ArrayList<>();
        for (Long id : ids) {
            recebidas.add(receberUma(id, form.getIdUserDevolucao(), logado.getId(), agora));
        }
        return recebidas;
    }

    /** P1-22: retirada lançada errado sai da conta sem apagar o registro (só administrador do módulo). */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public RetiradaControleChavesDto cancelarRetirada(Long idRequisicao, CancelamentoControleChavesForm form) {
        UsuarioAutenticado logado = autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.ADMIN);
        if (!idValido(idRequisicao)) {
            throw new EntradaInvalidaException("Retirada inválida");
        }
        String motivo = form == null ? null : textoOuNulo(form.getTxMotivoCancelamento());
        if (motivo == null) {
            throw new EntradaInvalidaException("Informe o motivo do cancelamento");
        }
        RequisicaoChaveConsulta atual = controleChavesRepository.buscarPorId(idRequisicao);
        exigirAberta(atual);
        controleChavesRepository.cancelarRetirada(idRequisicao, logado.getId(), agora(), motivo);
        return converterSeguro(controleChavesRepository.buscarPorId(idRequisicao));
    }

    // ---------------------------------------------------------------- configuração (P1-37)

    @Override
    @Transactional(readOnly = true)
    public ConfiguracaoControleChavesDto buscarConfiguracao() {
        UsuarioAutenticado logado = autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.LEITURA);
        return configuracao(logado, cargosLiberadores());
    }

    @Override
    public ConfiguracaoControleChavesDto salvarConfiguracao(ConfiguracaoControleChavesForm form) {
        UsuarioAutenticado logado = autorizacao.exigir(Modulo.CONTROLE_CHAVES, Acao.ADMIN);
        List<Long> ids = form == null ? Collections.emptyList() : idsValidos(form.getIdsCargosLiberadores());
        List<Long> ordenados = ids.stream().sorted().collect(Collectors.toList());
        if (ordenados.isEmpty()) {
            configuracaoSistemaRepository.remover(CHAVE_CARGOS_LIBERADORES);
        } else {
            String csv = ordenados.stream().map(String::valueOf).collect(Collectors.joining(","));
            configuracaoSistemaRepository.salvar(CHAVE_CARGOS_LIBERADORES, csv, logado.getId());
        }
        return configuracao(logado, ordenados);
    }

    // ---------------------------------------------------------------- aviso de atraso (P1-29)

    @Override
    @Scheduled(fixedDelay = 900_000L, initialDelay = 120_000L)
    public void avisarRetiradasAtrasadas() {
        try {
            LocalDateTime agora = agora();
            for (RequisicaoChaveConsulta atrasada : controleChavesRepository.listarAtrasadasSemAviso(agora)) {
                avisarAtraso(atrasada, agora);
            }
        } catch (RuntimeException e) {
            log.warn("Controle de chaves: aviso de atraso não rodou: {}", e.getMessage());
        }
    }

    private void avisarAtraso(RequisicaoChaveConsulta atrasada, LocalDateTime agora) {
        // Marca antes de avisar: se duas instâncias rodarem juntas, só uma consegue marcar e avisa.
        if (!controleChavesRepository.marcarAvisoAtraso(atrasada.getIdRequisicao(), agora)) {
            return;
        }
        Long destino = atrasada.getIdUserLiberacao();
        if (destino == null) {
            return;
        }
        String item = nomeItem(atrasada);
        String pessoa = atrasada.getNmPessoaRetirante() == null ? "Alguém" : atrasada.getNmPessoaRetirante();
        String corpo = pessoa + " ainda está com " + item + " (" + atrasada.getCdRetirada() + "). Devolução prevista para "
                + atrasada.getDtPrevisaoDevolucao().format(DIA_HORA) + ".";
        notificacaoService.chaveAtrasada(destino, atrasada.getIdRequisicao(), "Chave atrasada: " + item, corpo);
    }

    // ---------------------------------------------------------------- regras internas

    private Long gravarRetirada(RequisicaoChave requisicao, UsuarioAutenticado logado, LocalDateTime agora, boolean emLote, String cdLote) {
        // P1-10: o código sai do número da própria retirada, então nunca se repete.
        Long id = controleChavesRepository.proximoIdRequisicao();
        requisicao.setId(id);
        requisicao.setIdUserLiberacao(logado.getId());
        requisicao.setCdRetirada(codigo("RET", agora.getYear(), id));
        // O lote leva o número da primeira retirada dele (LOT-2026-000123).
        String lote = null;
        if (emLote) {
            lote = cdLote == null ? codigo("LOT", agora.getYear(), id) : cdLote;
        }
        requisicao.setCdLoteRetirada(lote);
        requisicao.setDtRetirada(agora);
        requisicao.setNmStatusRequisicao(StatusRequisicaoChaveEnum.ABERTO.name());
        return controleChavesRepository.criarRetirada(requisicao);
    }

    private RetiradaControleChavesDto receberUma(Long idRequisicao, Long idDevolucaoInformado, Long idRecebedor, LocalDateTime agora) {
        if (!idValido(idRequisicao)) {
            throw new EntradaInvalidaException("Retirada inválida");
        }
        RequisicaoChaveConsulta atual = controleChavesRepository.buscarPorId(idRequisicao);
        exigirAberta(atual);
        // P1-21: quem devolveu é, por padrão, quem retirou; pode ser outra pessoa ativa.
        Long idDevolucao = atual.getIdUserRetirada();
        if (idValido(idDevolucaoInformado) && !idDevolucaoInformado.equals(atual.getIdUserRetirada())) {
            exigirUsuarioAtivo(idDevolucaoInformado, "Quem devolveu precisa ser um usuário ativo");
            idDevolucao = idDevolucaoInformado;
        }
        controleChavesRepository.receberRetirada(idRequisicao, idRecebedor, idDevolucao, agora, StatusRequisicaoChaveEnum.RECEBIDO.name());
        RequisicaoChaveConsulta recebida = controleChavesRepository.buscarPorId(idRequisicao);
        validarConsistencia(recebida);
        if (!idRecebedor.equals(recebida.getIdUserRecebimento())) {
            throw new EntradaInvalidaException("A retirada já foi recebida por outro usuário");
        }
        return RetiradaControleChavesDto.converterToDto(recebida);
    }

    private void exigirAberta(RequisicaoChaveConsulta atual) {
        validarConsistencia(atual);
        StatusRequisicaoChaveEnum status = validarStatus(atual.getNmStatusRequisicao());
        if (status == StatusRequisicaoChaveEnum.RECEBIDO) {
            throw new EntradaInvalidaException("Essa chave já foi devolvida");
        }
        if (status == StatusRequisicaoChaveEnum.CANCELADO) {
            throw new EntradaInvalidaException("Essa retirada foi cancelada");
        }
    }

    /** P1-09: a mesma chave não sai duas vezes; a mensagem diz com quem ela está. */
    private void exigirItemLivre(Long idApartamento, Long idFerramenta) {
        Optional<RequisicaoChaveConsulta> emCampo = controleChavesRepository.itemEmCampo(idApartamento, idFerramenta);
        if (emCampo.isPresent()) {
            throw new EntradaInvalidaException(mensagemItemEmCampo(emCampo.get(), agora().toLocalDate()));
        }
    }

    static String mensagemItemEmCampo(RequisicaoChaveConsulta aberta, LocalDate hoje) {
        boolean ferramenta = aberta.getIdFerramenta() != null && aberta.getIdApartamentoVistoria() == null;
        String inicio = ferramenta ? "Essa ferramenta já está em campo" : "Essa chave já está em campo";
        String pessoa = aberta.getNmPessoaRetirante() == null ? "outra pessoa" : aberta.getNmPessoaRetirante();
        LocalDateTime desde = aberta.getDtRetirada();
        String quando = desde == null ? "" : " desde " + (desde.toLocalDate().equals(hoje) ? desde.format(HORA) : desde.format(DIA_HORA));
        return inicio + " com " + pessoa + quando + " (" + aberta.getCdRetirada() + ").";
    }

    private void exigirPodeLiberar(UsuarioAutenticado logado) {
        if (!podeLiberar(logado, cargosLiberadores())) {
            throw new AcessoNegadoException("Seu cargo não está entre os que podem liberar chaves. Peça a um administrador do Controle de Chaves.");
        }
    }

    private boolean podeLiberar(UsuarioAutenticado logado, List<Long> cargos) {
        if (logado.acao(Modulo.CONTROLE_CHAVES).atende(Acao.ADMIN) || cargos.isEmpty()) {
            return true;
        }
        return controleChavesRepository.cargoDoUsuario(logado.getId()).map(cargos::contains).orElse(false);
    }

    private ConfiguracaoControleChavesDto configuracao(UsuarioAutenticado logado, List<Long> cargos) {
        Acao acao = logado.acao(Modulo.CONTROLE_CHAVES);
        return ConfiguracaoControleChavesDto.builder()
                .idsCargosLiberadores(cargos)
                .inPodeLiberar(acao.atende(Acao.ESCRITA) && podeLiberar(logado, cargos))
                .inPodeCancelar(acao.atende(Acao.ADMIN))
                .build();
    }

    private List<Long> cargosLiberadores() {
        return configuracaoSistemaRepository.buscar(CHAVE_CARGOS_LIBERADORES)
                .map(ControleChavesServiceImpl::lerIds)
                .orElse(Collections.emptyList());
    }

    static List<Long> lerIds(String csv) {
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(v -> v.matches("\\d{1,18}"))
                .map(Long::valueOf)
                .filter(v -> v > 0)
                .distinct()
                .collect(Collectors.toList());
    }

    private void exigirUsuarioAtivo(Long idUsuario, String mensagem) {
        if (!controleChavesRepository.usuarioAtivo(idUsuario)) {
            throw new EntradaInvalidaException(mensagem);
        }
    }

    /** P1-18: previsão no passado só é recusada se passou de um dia (relógio do celular pode estar diferente). */
    private static void validarPrevisao(LocalDateTime previsao, LocalDateTime agora) {
        if (previsao != null && previsao.isBefore(agora.minusHours(HORAS_TOLERANCIA_PREVISAO))) {
            throw new EntradaInvalidaException("A previsão de devolução não pode ser num dia que já passou");
        }
    }

    /** P1-26: os cartões No quadro e Entregues abrem a lista daquele grupo. */
    static String grupoApartamentos(String grupo) {
        if (textoVazio(grupo)) {
            return "";
        }
        String valor = grupo.trim().toUpperCase(Locale.ROOT);
        if (!GRUPOS_APARTAMENTO.contains(valor)) {
            throw new EntradaInvalidaException("Grupo de apartamentos inválido: " + grupo);
        }
        return valor;
    }

    /** P1-01: a obra salva na tela vira a lista de fases; obra que não existe mais = sem filtro. */
    private List<Long> fasesDaObra(String idObra) {
        if (textoVazio(idObra)) {
            return null;
        }
        List<Long> fases = controleChavesRepository.fasesDaObra(idObra.trim());
        return fases.isEmpty() ? null : fases;
    }

    private static String rotuloObra(ObraControleChaves fase, boolean variasObras) {
        String nomeFase;
        if (!textoVazio(fase.getNmFase())) {
            nomeFase = fase.getNmFase().trim();
        } else if (fase.getCdFase() == null) {
            nomeFase = "Fase " + fase.getIdFase();
        } else {
            nomeFase = fase.getCdFase().trim();
        }
        return variasObras && !textoVazio(fase.getNmObra()) ? fase.getNmObra().trim() + " · " + nomeFase : nomeFase;
    }

    private static List<PessoaEmCampoControleChavesDto> agruparPorPessoa(List<RetiradaControleChavesDto> abertas) {
        Map<String, PessoaEmCampoControleChavesDto> porPessoa = new LinkedHashMap<>();
        for (RetiradaControleChavesDto aberta : abertas) {
            Long id = aberta.getRetiranteControleChavesDto() == null ? null : aberta.getRetiranteControleChavesDto().getIdUserRetirada();
            String nome = aberta.getRetiranteControleChavesDto() == null ? null : aberta.getRetiranteControleChavesDto().getNmPessoaRetirante();
            String chave = id != null ? "id:" + id : "nome:" + nome;
            porPessoa.computeIfAbsent(chave, k -> PessoaEmCampoControleChavesDto.builder()
                    .idUserRetirada(id).nmPessoaRetirante(nome == null ? "Sem nome" : nome).qtItens(0L).build());
            PessoaEmCampoControleChavesDto pessoa = porPessoa.get(chave);
            pessoa.setQtItens(pessoa.getQtItens() + 1);
        }
        return porPessoa.values().stream()
                .sorted(Comparator.comparing(PessoaEmCampoControleChavesDto::getQtItens).reversed()
                        .thenComparing(p -> p.getNmPessoaRetirante().toLowerCase(Locale.ROOT)))
                .collect(Collectors.toList());
    }

    /**
     * P1-11: um registro antigo com dados que não batem não derruba a lista inteira; ele aparece marcado e o id vai
     * para o log. Receber e cancelar continuam exigindo os dados certos.
     */
    private RetiradaControleChavesDto converterSeguro(RequisicaoChaveConsulta consulta) {
        RetiradaControleChavesDto dto = RetiradaControleChavesDto.converterToDto(consulta);
        try {
            validarConsistencia(consulta);
        } catch (EntradaInvalidaException e) {
            log.warn("Controle de chaves: retirada {} com dados incompletos: {}", consulta.getIdRequisicao(), e.getMessage());
            dto.setInDadosIncompletos(Boolean.TRUE);
        }
        return dto;
    }

    private void validarConsistencia(RequisicaoChaveConsulta consulta) {
        StatusRequisicaoChaveEnum status = validarStatus(consulta.getNmStatusRequisicao());
        boolean temRecebedor = Boolean.TRUE.equals(consulta.getInRecebedor()) || consulta.getIdUserRecebimento() != null;
        boolean recebimentoInformado = consulta.getDtRecebimento() != null && temRecebedor;
        boolean recebimentoAusente = consulta.getDtRecebimento() == null && !temRecebedor;
        boolean recebidaOk = status == StatusRequisicaoChaveEnum.RECEBIDO && recebimentoInformado;
        boolean semRecebimentoOk = status != StatusRequisicaoChaveEnum.RECEBIDO && recebimentoAusente;
        if (!recebidaOk && !semRecebimentoOk) {
            throw new EntradaInvalidaException("Status e dados de recebimento da retirada são inconsistentes");
        }
    }

    private TipoItemControleChavesEnum validarItemRetirada(NovaRetiradaControleChavesForm form) {
        TipoItemControleChavesEnum tipoItem = tipoItem(form.getNmTipoItem());
        boolean temApartamento = idValido(form.getIdApartamentoVistoria());
        boolean temFerramenta = idValido(form.getIdFerramenta());
        if (tipoItem == TipoItemControleChavesEnum.APARTAMENTO && (!temApartamento || temFerramenta)) {
            throw new EntradaInvalidaException("Informe apenas o apartamento para uma retirada do tipo Apartamento");
        }
        if (tipoItem == TipoItemControleChavesEnum.FERRAMENTA && (!temFerramenta || temApartamento)) {
            throw new EntradaInvalidaException("Informe apenas a ferramenta para uma retirada do tipo Ferramenta");
        }
        return tipoItem;
    }

    private static TipoItemControleChavesEnum tipoItem(String nmTipoItem) {
        try {
            return TipoItemControleChavesEnum.from(nmTipoItem);
        } catch (IllegalArgumentException ex) {
            throw new EntradaInvalidaException("Tipo do item inválido: " + nmTipoItem);
        }
    }

    private static StatusRequisicaoChaveEnum validarStatus(String nmStatusRequisicao) {
        try {
            return StatusRequisicaoChaveEnum.from(nmStatusRequisicao);
        } catch (IllegalArgumentException ex) {
            throw new EntradaInvalidaException("Status de retirada inválido: " + nmStatusRequisicao);
        }
    }

    /** Código legível e único: o número da retirada no ano em que saiu (RET-2026-000123). */
    static String codigo(String prefixo, int ano, long id) {
        return String.format(Locale.ROOT, "%s-%d-%06d", prefixo, ano, id);
    }

    static String normalizarCodigo(String codigo) {
        if (codigo == null) {
            return "";
        }
        String texto = codigo.trim().toUpperCase(Locale.ROOT);
        if (texto.startsWith(PREFIXO_QR)) {
            texto = texto.substring(PREFIXO_QR.length()).trim();
        }
        return texto;
    }

    static Long numeroDoCodigo(String codigoNormalizado) {
        Matcher m = PADRAO_CODIGO.matcher(codigoNormalizado);
        return m.matches() ? Long.valueOf(m.group(1)) : null;
    }

    /** Texto para ILIKE com %, _ e \ escapados (a busca acha o texto digitado, não um curinga). */
    static String padraoBusca(String busca) {
        if (textoVazio(busca)) {
            return "";
        }
        String escapado = busca.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escapado + "%";
    }

    private static boolean entregue(ItemControleChavesConsulta item) {
        return item.getNmStatusVistoria() != null
                && STATUS_ENTREGUE.contains(item.getNmStatusVistoria().trim().toUpperCase(Locale.ROOT));
    }

    private static String nomeItem(RequisicaoChaveConsulta consulta) {
        if (consulta.getNmApartamentoVistoria() != null) {
            return "a chave do " + consulta.getNmApartamentoVistoria();
        }
        return consulta.getNmFerramenta() == null ? "a chave" : consulta.getNmFerramenta();
    }

    private static List<Long> idsValidos(List<Long> ids) {
        if (ids == null) {
            return Collections.emptyList();
        }
        return ids.stream().filter(Objects::nonNull).filter(id -> id > 0).distinct().collect(Collectors.toList());
    }

    private LocalDateTime agora() {
        return LocalDateTime.now(clock.withZone(FUSO));
    }

    private static String iso(LocalDateTime data) {
        return data == null ? null : data.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }

    private static int quantidadePorPagina(int nrQuantidadePorPagina) {
        return nrQuantidadePorPagina > 0 ? Math.min(nrQuantidadePorPagina, MAX_POR_PAGINA) : QUANTIDADE_POR_PAGINA_PADRAO;
    }

    private static long offset(int nrQuantidadePorPagina, int nrPagina) {
        return (long) Math.max(0, nrPagina) * quantidadePorPagina(nrQuantidadePorPagina);
    }

    private static boolean textoVazio(String valor) {
        return valor == null || valor.trim().isEmpty();
    }

    private static String textoOuNulo(String valor) {
        return textoVazio(valor) ? null : valor.trim();
    }

    private static boolean idValido(Long id) {
        return id != null && id > 0;
    }
}
