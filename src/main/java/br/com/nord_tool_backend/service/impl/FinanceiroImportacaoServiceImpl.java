package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.FinanceiroCategoria;
import br.com.nord_tool_backend.domain.FinanceiroImportacao;
import br.com.nord_tool_backend.domain.FinanceiroLancamento;
import br.com.nord_tool_backend.domain.FinanceiroPessoa;
import br.com.nord_tool_backend.domain.FinanceiroRegraCategoria;
import br.com.nord_tool_backend.domain.enums.TipoProjecaoEnum;
import br.com.nord_tool_backend.dto.FinanceiroAchadoDto;
import br.com.nord_tool_backend.dto.FinanceiroImportacaoDto;
import br.com.nord_tool_backend.dto.FinanceiroSugestaoCategoriaDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.FinanceiroRegraCategoriaForm;
import br.com.nord_tool_backend.repository.FinanceiroImportacaoRepository;
import br.com.nord_tool_backend.repository.FinanceiroProjecaoRepository;
import br.com.nord_tool_backend.repository.FinanceiroRegraCategoriaRepository;
import br.com.nord_tool_backend.repository.FinanceiroRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.EscopoDono;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.FinanceiroImportacaoService;
import br.com.nord_tool_backend.service.financeiro.importacao.CategorizadorExtrato;
import br.com.nord_tool_backend.service.financeiro.importacao.ConciliadorExtrato;
import br.com.nord_tool_backend.service.financeiro.importacao.LeitorExtrato;
import br.com.nord_tool_backend.service.financeiro.importacao.MovimentoExtrato;
import br.com.nord_tool_backend.service.financeiro.importacao.ParTransferencia;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Importação de extrato (SPEC-39 E02). O conteúdo fica só em memória: grava os lançamentos e o hash do arquivo.
 * Cada movimentação vira um lançamento com cdRequisicao estável (dono, data, valor, descrição e a ordem entre
 * iguais), então anexar o mesmo extrato de novo, ou um período que se sobrepõe, não duplica nada.
 * O log só registra contagens: nada de descrição, valor ou data.
 */
@Service
@Slf4j
public class FinanceiroImportacaoServiceImpl implements FinanceiroImportacaoService {

    static final int TAMANHO_MAXIMO = 5 * 1024 * 1024;
    static final int LINHAS_MAXIMAS = 5000;
    static final String A_CLASSIFICAR = "A classificar";
    static final String TRANSFERENCIA = "Transferência entre contas";
    private static final int TAMANHO_DESCRICAO = 500;
    private static final int MAXIMO_ACHADOS = 50;
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final FinanceiroImportacaoRepository importacoes;
    private final FinanceiroRepository financeiro;
    private final FinanceiroProjecaoRepository projecao;
    private final FinanceiroRegraCategoriaRepository regras;
    /** Os leitores de formato (E03); ObjectProvider para o contexto subir mesmo sem nenhum. Em ordem de @Order. */
    private final ObjectProvider<LeitorExtrato> leitores;
    private final EscopoDono escopo;
    private final AutorizacaoService autorizacao;

    public FinanceiroImportacaoServiceImpl(FinanceiroImportacaoRepository importacoes, FinanceiroRepository financeiro,
            FinanceiroProjecaoRepository projecao, FinanceiroRegraCategoriaRepository regras, ObjectProvider<LeitorExtrato> leitores, EscopoDono escopo, AutorizacaoService autorizacao) {
        this.importacoes = importacoes;
        this.financeiro = financeiro;
        this.projecao = projecao;
        this.regras = regras;
        this.leitores = leitores;
        this.escopo = escopo;
        this.autorizacao = autorizacao;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FinanceiroImportacaoDto importar(String nomeArquivo, byte[] conteudo, Long idPessoa, String nmConta, Long idUsuario) {
        autorizacao.exigir(Modulo.FINANCEIRO, Acao.ESCRITA);
        if (conteudo == null || conteudo.length == 0) throw invalido("Anexe o arquivo do extrato");
        if (conteudo.length > TAMANHO_MAXIMO) throw invalido("O extrato deve ter até 5 MB");
        LeitorExtrato leitor = leitores.orderedStream().filter(l -> l.reconhece(nomeArquivo, conteudo)).findFirst()
                .orElseThrow(() -> invalido("Formato de extrato não reconhecido. Baixe o extrato do banco em OFX, CSV, XLSX ou PDF."));
        List<MovimentoExtrato> movimentos = leitor.ler(conteudo);
        if (movimentos.isEmpty()) throw invalido("Nenhuma movimentação encontrada no extrato");
        if (movimentos.size() > LINHAS_MAXIMAS) throw invalido("O extrato pode ter até " + LINHAS_MAXIMAS + " movimentações por vez");

        financeiro.garantirInicio();
        FinanceiroPessoa dePessoa = pessoa(idPessoa);
        Long pessoa = dePessoa.getId();
        Map<String, Long> aClassificar = new HashMap<>();
        List<FinanceiroCategoria> categorias = new ArrayList<>(financeiro.listarCategorias());
        List<FinanceiroRegraCategoria> aprendidas = regras.listar();
        Long dono = escopo.dono();
        String conta = conta(nmConta);
        LocalDate inicio = movimentos.stream().map(MovimentoExtrato::data).min(LocalDate::compareTo).orElseThrow();
        LocalDate fim = movimentos.stream().map(MovimentoExtrato::data).max(LocalDate::compareTo).orElseThrow();
        ConciliadorExtrato conferencia = new ConciliadorExtrato(importacoes.candidatos(ConciliadorExtrato.inicioDaBusca(inicio), ConciliadorExtrato.fimDaBusca(fim)));

        ParTransferencia pares = new ParTransferencia(conferencia.existentes(), dePessoa.getNmPessoa());
        Map<String, Long> transferencia = new HashMap<>();

        FinanceiroImportacao imp = new FinanceiroImportacao();
        imp.setNmConta(conta);
        imp.setCdFormato(leitor.formato());
        imp.setCdHashArquivo(sha256(conteudo));
        imp.setIdUsuarioCriacao(idUsuario);
        imp.setId(importacoes.inserir(imp));

        Map<String, Integer> ocorrencias = new HashMap<>();
        Map<LocalDate, Boolean> fechados = new HashMap<>();
        int lancadas = 0;
        int repetidas = 0;
        int mesFechado = 0;
        int semCategoria = 0;
        int jaLancadas = 0;
        int revisar = 0;
        int transferencias = 0;
        int categoriasNovas = 0;
        List<FinanceiroAchadoDto> achados = new ArrayList<>();
        for (MovimentoExtrato m : movimentos) {
            String chave = chave(dono, conta, m);
            int ordem = ocorrencias.merge(chave, 1, Integer::sum);
            String requisicao = UUID.nameUUIDFromBytes((chave + "#" + ordem).getBytes(StandardCharsets.UTF_8)).toString();
            LocalDate competencia = m.data().withDayOfMonth(1);
            if (fechados.computeIfAbsent(competencia, this::fechado)) {
                mesFechado++;
                continue;
            }
            if (financeiro.buscarLancamentoPorRequisicao(requisicao).isPresent()) {
                repetidas++;
                continue;
            }
            Long provavel = CategorizadorExtrato.categoria(m, categorias, aprendidas).orElse(null);
            ConciliadorExtrato.Casamento casou = conferencia.conferir(m, conta, provavel);
            if (casou.resultado() == ConciliadorExtrato.Resultado.REPETIDA) {
                repetidas++;
                continue;
            }
            if (casou.resultado() == ConciliadorExtrato.Resultado.JA_LANCADA) {
                jaLancadas++;
                if (!Boolean.TRUE.equals(casou.existente().getInRealizado())) importacoes.confirmar(casou.existente().getId());
                achar(achados, "JA_LANCADA", casou.existente(), "Já estava lançado à mão; o extrato confirmou e não criou outro");
                continue;
            }
            String tipo = m.entrada() ? "ENTRADA" : "SAIDA";
            FinanceiroLancamento l = new FinanceiroLancamento();
            l.setNmConta(conta);
            if (casou.resultado() == ConciliadorExtrato.Resultado.PARECIDA) {
                l.setInRevisar(true);
                l.setDsRevisar(motivoParecida(casou.existente()));
            }
            l.setCdRequisicao(requisicao);
            l.setDtCompetencia(competencia);
            l.setDtLancamento(m.data());
            Long categoria = provavel;
            Optional<CategorizadorExtrato.CategoriaNova> nova = categoria == null ? CategorizadorExtrato.categoriaParaCriar(m) : Optional.empty();
            if (nova.isPresent() && !jaExiste(nova.get(), categorias)) {
                categoria = criarCategoria(nova.get(), categorias);
                categoriasNovas++;
                achar(achados, "CATEGORIA_NOVA", lancamentoDe(m, tipo), "Categoria nova criada a partir do extrato: " + nova.get().nome());
            }
            l.setIdCategoria(categoria != null ? categoria : aClassificar.computeIfAbsent(tipo, this::categoriaAClassificar));
            l.setIdPessoa(pessoa);
            l.setDsLancamento(descricao(m.descricao()));
            l.setVlLancamento(m.valor().abs());
            l.setInRealizado(true);
            l.setIdUsuarioCriacao(idUsuario);
            l.setIdImportacao(imp.getId());
            Optional<Long> id = financeiro.inserirLancamento(l);
            if (id.isPresent()) {
                lancadas++;
                if (categoria == null) semCategoria++;
                l.setId(id.get());
                l.setCdTipo(tipo);
                if (Boolean.TRUE.equals(l.getInRevisar())) {
                    revisar++;
                    achar(achados, "REVISAR", l, l.getDsRevisar());
                }
                Optional<ParTransferencia.Par> par = pares.par(l);
                if (par.isPresent() && par.get().forte()) {
                    transferencias++;
                    if (categoria == null) semCategoria--;
                    parear(l, par.get().outro(), transferencia);
                    achar(achados, "TRANSFERENCIA", l, motivoTransferencia(l, par.get().outro()));
                } else if (par.isPresent()) {
                    String motivo = "Pode ser transferência entre suas contas: " + motivoTransferencia(l, par.get().outro()).replace(" Não conta", " Se for, ela não conta");
                    importacoes.marcarRevisar(l.getId(), motivo.length() > 200 ? motivo.substring(0, 200) : motivo);
                    if (!Boolean.TRUE.equals(l.getInRevisar())) revisar++;
                    achar(achados, "TRANSFERENCIA_POSSIVEL", l, motivo).setIdLancamentoPar(par.get().outro().getId());
                }
            } else {
                repetidas++;
            }
        }
        imp.setDtInicio(inicio);
        imp.setDtFim(fim);
        imp.setQtLinhas(movimentos.size());
        imp.setQtLancadas(lancadas);
        imp.setQtRepetidas(repetidas);
        imp.setQtMesFechado(mesFechado);
        imp.setQtAClassificar(semCategoria);
        imp.setQtJaLancadas(jaLancadas);
        imp.setQtRevisar(revisar);
        imp.setQtTransferencias(transferencias);
        imp.setQtCategoriasNovas(categoriasNovas);
        importacoes.gravarTotais(imp);
        log.info("Extrato importado: formato={}, linhas={}, lancadas={}, repetidas={}, jaLancadas={}, revisar={}, mesFechado={}",
                leitor.formato(), movimentos.size(), lancadas, repetidas, jaLancadas, revisar, mesFechado);
        if (transferencias > 0) log.info("Transferências entre contas reconhecidas: {}", transferencias);
        FinanceiroImportacaoDto dto = FinanceiroImportacaoDto.de(importacoes.buscar(imp.getId()).orElse(imp));
        dto.setAchados(achados);
        return dto;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void marcarRevisado(Long idLancamento) {
        autorizacao.exigir(Modulo.FINANCEIRO, Acao.ESCRITA);
        if (importacoes.marcarRevisado(idLancamento) == 0) throw new NaoEncontradoException("Lançamento para revisar não encontrado");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void desfazerTransferencia(Long idLancamento) {
        autorizacao.exigir(Modulo.FINANCEIRO, Acao.ESCRITA);
        FinanceiroLancamento l = financeiro.buscarLancamento(idLancamento).orElseThrow(() -> new NaoEncontradoException("Lançamento não encontrado"));
        if (!Boolean.TRUE.equals(l.getInTransferencia())) throw invalido("Este lançamento não está marcado como transferência");
        importacoes.soltar(l.getId(), categoriaAClassificar(l.getCdTipo()));
        if (l.getIdLancamentoPar() != null) {
            financeiro.buscarLancamento(l.getIdLancamentoPar()).ifPresent(p -> importacoes.soltar(p.getId(), categoriaAClassificar(p.getCdTipo())));
        }
        log.info("Transferência entre contas desfeita pela pessoa");
    }

    /** Uma categoria com esse nome que a pessoa desativou não volta sozinha: o lançamento fica em "A classificar". */
    private static boolean jaExiste(CategorizadorExtrato.CategoriaNova nova, List<FinanceiroCategoria> categorias) {
        String nome = CategorizadorExtrato.padrao(nova.nome());
        return categorias.stream().anyMatch(c -> nova.tipo().equals(c.getCdTipo()) && nome.equals(CategorizadorExtrato.padrao(c.getNmCategoria())));
    }

    /** Cria a categoria e a põe na lista em uso, para as próximas linhas do mesmo extrato caírem nela. */
    private Long criarCategoria(CategorizadorExtrato.CategoriaNova nova, List<FinanceiroCategoria> categorias) {
        FinanceiroCategoria c = new FinanceiroCategoria();
        c.setNmCategoria(nova.nome());
        c.setCdTipo(nova.tipo());
        c.setCdProjecao(nova.projecao());
        c.setInFixa(false);
        c.setNrOrdem(50);
        c.setInAtivo(true);
        c.setId(financeiro.inserirCategoria(c));
        categorias.add(c);
        return c.getId();
    }

    private static FinanceiroLancamento lancamentoDe(MovimentoExtrato m, String tipo) {
        FinanceiroLancamento l = new FinanceiroLancamento();
        l.setDtLancamento(m.data());
        l.setDsLancamento(descricao(m.descricao()));
        l.setVlLancamento(m.valor().abs());
        l.setCdTipo(tipo);
        return l;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmarTransferencia(Long idLancamento, Long idPar) {
        autorizacao.exigir(Modulo.FINANCEIRO, Acao.ESCRITA);
        FinanceiroLancamento a = financeiro.buscarLancamento(idLancamento).orElseThrow(() -> new NaoEncontradoException("Lançamento não encontrado"));
        FinanceiroLancamento b = financeiro.buscarLancamento(idPar).orElseThrow(() -> new NaoEncontradoException("Lançamento não encontrado"));
        if (a.getCdTipo() == null || a.getCdTipo().equals(b.getCdTipo()) || a.getVlLancamento() == null
                || a.getVlLancamento().compareTo(b.getVlLancamento()) != 0) {
            throw invalido("Transferência é uma saída e uma entrada no mesmo valor");
        }
        if (Boolean.TRUE.equals(a.getInTransferencia()) || Boolean.TRUE.equals(b.getInTransferencia())) {
            throw invalido("Um dos lançamentos já está em outra transferência");
        }
        parear(a, b, new HashMap<>());
        importacoes.marcarRevisado(a.getId());
        importacoes.marcarRevisado(b.getId());
        log.info("Transferência entre contas confirmada pela pessoa");
    }

    /** Os dois lados vão para "Transferência entre contas" (de entrada e de saída) e ficam fora dos totais. */
    private void parear(FinanceiroLancamento novo, FinanceiroLancamento outro, Map<String, Long> categorias) {
        importacoes.parear(novo.getId(), outro.getId(), categorias.computeIfAbsent(novo.getCdTipo(), t -> categoriaDoSistema(TRANSFERENCIA, t)));
        importacoes.parear(outro.getId(), novo.getId(), categorias.computeIfAbsent(outro.getCdTipo(), t -> categoriaDoSistema(TRANSFERENCIA, t)));
        outro.setInTransferencia(true);
    }

    private static String motivoTransferencia(FinanceiroLancamento novo, FinanceiroLancamento outro) {
        FinanceiroLancamento saida = "SAIDA".equals(novo.getCdTipo()) ? novo : outro;
        FinanceiroLancamento entrada = saida == novo ? outro : novo;
        return "Saiu de " + nomeConta(saida) + " em " + saida.getDtLancamento().format(DIA) + " e entrou em " + nomeConta(entrada)
                + " em " + entrada.getDtLancamento().format(DIA) + ". Não conta como gasto nem como receita.";
    }

    private static String nomeConta(FinanceiroLancamento l) {
        return l.getNmConta() == null || l.getNmConta().isBlank() ? "uma conta" : l.getNmConta();
    }

    private static FinanceiroAchadoDto achar(List<FinanceiroAchadoDto> achados, String tipo, FinanceiroLancamento l, String motivo) {
        FinanceiroAchadoDto a = new FinanceiroAchadoDto(tipo, l.getId(), l.getDtLancamento(), l.getDsLancamento(), l.getVlLancamento(), l.getCdTipo(), motivo, null);
        if (achados.size() < MAXIMO_ACHADOS) achados.add(a);
        return a;
    }

    private static String motivoParecida(FinanceiroLancamento outro) {
        String dia = outro.getDtLancamento().format(DIA);
        if (outro.getIdImportacao() == null) {
            return "Mesmo valor de um lançamento feito à mão em " + dia + ". Se for o mesmo, apague este e marque o outro como pago.";
        }
        String conta = outro.getNmConta() == null || outro.getNmConta().isBlank() ? "" : " (" + outro.getNmConta() + ")";
        return "Mesmo valor de um lançamento de " + dia + conta + ". Se for o mesmo, apague este.";
    }

    /** Nome da conta como a pessoa escreveu, sem espaços sobrando; vazio vira nulo (extrato sem conta). */
    static String conta(String nmConta) {
        if (nmConta == null) return null;
        String c = nmConta.trim().replaceAll("\\s+", " ");
        if (c.isEmpty()) return null;
        return c.length() > 60 ? c.substring(0, 60) : c;
    }

    @Override
    @Transactional(readOnly = true)
    public List<FinanceiroImportacaoDto> listar() {
        autorizacao.exigir(Modulo.FINANCEIRO, Acao.LEITURA);
        return importacoes.listar().stream().map(FinanceiroImportacaoDto::de).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FinanceiroImportacaoDto desfazer(Long id) {
        autorizacao.exigir(Modulo.FINANCEIRO, Acao.ESCRITA);
        FinanceiroImportacao imp = importacoes.buscar(id).orElseThrow(() -> new NaoEncontradoException("Importação não encontrada"));
        if ("DESFEITA".equals(imp.getCdSituacao())) throw invalido("Esta importação já foi desfeita");
        importacoes.soltarDaImportacao(id);
        importacoes.desfazerLancamentos(id);
        int ficaram = importacoes.contarLancamentos(id);
        if (ficaram > 0) {
            throw invalido(ficaram + " lançamento(s) desta importação estão em mês fechado. Reabra o mês e desfaça de novo.");
        }
        importacoes.marcarDesfeita(id);
        log.info("Importação de extrato desfeita: lancadas={}", imp.getQtLancadas());
        return FinanceiroImportacaoDto.de(importacoes.buscar(id).orElse(imp));
    }

    @Override
    @Transactional(readOnly = true)
    public List<FinanceiroSugestaoCategoriaDto> sugestoesDeCategoria() {
        autorizacao.exigir(Modulo.FINANCEIRO, Acao.LEITURA);
        Map<String, FinanceiroSugestaoCategoriaDto> grupos = new LinkedHashMap<>();
        for (FinanceiroLancamento l : regras.pendentes(idsAClassificar())) {
            String padrao = CategorizadorExtrato.padrao(l.getDsLancamento());
            if (padrao.isEmpty()) continue;
            FinanceiroSugestaoCategoriaDto g = grupos.computeIfAbsent(l.getCdTipo() + "|" + padrao,
                    k -> new FinanceiroSugestaoCategoriaDto(padrao, l.getCdTipo(), 0, BigDecimal.ZERO, l.getDsLancamento()));
            g.setQtLancamentos(g.getQtLancamentos() + 1);
            g.setVlTotal(g.getVlTotal().add(l.getVlLancamento() == null ? BigDecimal.ZERO : l.getVlLancamento()));
        }
        List<FinanceiroSugestaoCategoriaDto> lista = new ArrayList<>(grupos.values());
        lista.sort(Comparator.comparingInt(FinanceiroSugestaoCategoriaDto::getQtLancamentos).reversed()
                .thenComparing(FinanceiroSugestaoCategoriaDto::getVlTotal, Comparator.reverseOrder()));
        return lista.size() > 30 ? new ArrayList<>(lista.subList(0, 30)) : lista;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int aprenderCategoria(FinanceiroRegraCategoriaForm form, Long idUsuario) {
        autorizacao.exigir(Modulo.FINANCEIRO, Acao.ESCRITA);
        String padrao = CategorizadorExtrato.padrao(form.getDsPadrao());
        if (padrao.isEmpty()) throw invalido("A descrição precisa ter letras");
        String tipo = form.getCdTipo();
        FinanceiroCategoria destino = financeiro.listarCategorias().stream()
                .filter(c -> c.getId().equals(form.getIdCategoria())).findFirst()
                .orElseThrow(() -> invalido("Categoria não encontrada"));
        if (!destino.getCdTipo().equals(tipo)) throw invalido("A categoria precisa ser do mesmo tipo (entrada ou saída)");
        if (A_CLASSIFICAR.equalsIgnoreCase(destino.getNmCategoria())) throw invalido("Escolha uma categoria diferente de \"A classificar\"");
        FinanceiroRegraCategoria regra = new FinanceiroRegraCategoria();
        regra.setDsPadrao(padrao);
        regra.setCdTipo(tipo);
        regra.setIdCategoria(destino.getId());
        regras.gravar(regra, idUsuario);
        List<Long> pendentes = idsAClassificar();
        List<Long> ids = regras.pendentes(pendentes).stream()
                .filter(l -> tipo.equals(l.getCdTipo()) && (" " + CategorizadorExtrato.padrao(l.getDsLancamento()) + " ").contains(" " + padrao + " "))
                .map(FinanceiroLancamento::getId).toList();
        int movidos = regras.reclassificar(ids, pendentes, destino.getId());
        log.info("Regra de categoria gravada: reclassificados={}", movidos);
        return movidos;
    }

    private List<Long> idsAClassificar() {
        return financeiro.listarCategorias().stream().filter(c -> A_CLASSIFICAR.equalsIgnoreCase(c.getNmCategoria()))
                .map(FinanceiroCategoria::getId).toList();
    }

    private boolean fechado(LocalDate competencia) {
        return projecao.buscarMes(competencia).map(m -> Boolean.TRUE.equals(m.getInFechado())).orElse(false);
    }

    private FinanceiroPessoa pessoa(Long idPessoa) {
        List<FinanceiroPessoa> pessoas = financeiro.listarPessoas();
        if (idPessoa != null) {
            return pessoas.stream().filter(p -> idPessoa.equals(p.getId()) && !Boolean.FALSE.equals(p.getInAtivo()))
                    .findFirst().orElseThrow(() -> invalido("Pessoa não encontrada"));
        }
        return pessoas.stream().filter(p -> !Boolean.FALSE.equals(p.getInAtivo())).findFirst()
                .orElseThrow(() -> invalido("Cadastre uma pessoa antes de importar o extrato"));
    }

    /** "A classificar" de entrada ou de saída: usa a que existe ou cria, sem projeção (cd_projecao MANUAL). */
    private Long categoriaAClassificar(String tipo) {
        return categoriaDoSistema(A_CLASSIFICAR, tipo);
    }

    private Long categoriaDoSistema(String nome, String tipo) {
        return financeiro.listarCategorias().stream()
                .filter(c -> tipo.equals(c.getCdTipo()) && nome.equalsIgnoreCase(c.getNmCategoria()))
                .findFirst().map(FinanceiroCategoria::getId).orElseGet(() -> {
                    FinanceiroCategoria c = new FinanceiroCategoria();
                    c.setNmCategoria(nome);
                    c.setCdTipo(tipo);
                    c.setCdProjecao(TipoProjecaoEnum.MANUAL.name());
                    c.setInFixa(false);
                    c.setNrOrdem(99);
                    c.setInAtivo(true);
                    return financeiro.inserirCategoria(c);
                });
    }

    /** Com conta, a chave leva o nome dela: o mesmo gasto em dois bancos são dois lançamentos. */
    static String chave(Long dono, String conta, MovimentoExtrato m) {
        String base = chave(dono, m);
        return conta == null ? base : base + "|" + normalizar(conta);
    }

    /** A mesma movimentação gera sempre a mesma chave, em qualquer arquivo do mesmo dono. */
    static String chave(Long dono, MovimentoExtrato m) {
        return "extrato|" + (dono == null ? "equipe" : dono) + "|" + m.data() + "|" + m.valor().stripTrailingZeros().toPlainString()
                + "|" + normalizar(m.descricao());
    }

    static String normalizar(String texto) {
        if (texto == null) return "";
        String semAcento = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return semAcento.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    private static String descricao(String texto) {
        String d = texto == null ? "" : texto.trim().replaceAll("\\s+", " ");
        if (d.isEmpty()) d = "Movimentação do extrato";
        return d.length() > TAMANHO_DESCRICAO ? d.substring(0, TAMANHO_DESCRICAO) : d;
    }

    private static String sha256(byte[] conteudo) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(conteudo));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível", e);
        }
    }

    private static EntradaInvalidaException invalido(String mensagem) {
        return new EntradaInvalidaException(mensagem);
    }
}
