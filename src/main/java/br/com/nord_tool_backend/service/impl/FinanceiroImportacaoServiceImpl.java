package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.domain.FinanceiroCategoria;
import br.com.nord_tool_backend.domain.FinanceiroImportacao;
import br.com.nord_tool_backend.domain.FinanceiroLancamento;
import br.com.nord_tool_backend.domain.FinanceiroPessoa;
import br.com.nord_tool_backend.domain.FinanceiroRegraCategoria;
import br.com.nord_tool_backend.domain.enums.TipoProjecaoEnum;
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
import br.com.nord_tool_backend.service.financeiro.importacao.LeitorExtrato;
import br.com.nord_tool_backend.service.financeiro.importacao.MovimentoExtrato;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
    private static final int TAMANHO_DESCRICAO = 500;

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
    public FinanceiroImportacaoDto importar(String nomeArquivo, byte[] conteudo, Long idPessoa, Long idUsuario) {
        autorizacao.exigir(Modulo.FINANCEIRO, Acao.ESCRITA);
        if (conteudo == null || conteudo.length == 0) throw invalido("Anexe o arquivo do extrato");
        if (conteudo.length > TAMANHO_MAXIMO) throw invalido("O extrato deve ter até 5 MB");
        LeitorExtrato leitor = leitores.orderedStream().filter(l -> l.reconhece(nomeArquivo, conteudo)).findFirst()
                .orElseThrow(() -> invalido("Formato de extrato não reconhecido. Baixe o extrato do banco em OFX, CSV, XLSX ou PDF."));
        List<MovimentoExtrato> movimentos = leitor.ler(conteudo);
        if (movimentos.isEmpty()) throw invalido("Nenhuma movimentação encontrada no extrato");
        if (movimentos.size() > LINHAS_MAXIMAS) throw invalido("O extrato pode ter até " + LINHAS_MAXIMAS + " movimentações por vez");

        financeiro.garantirInicio();
        Long pessoa = pessoa(idPessoa);
        Map<String, Long> aClassificar = new HashMap<>();
        List<FinanceiroCategoria> categorias = financeiro.listarCategorias();
        List<FinanceiroRegraCategoria> aprendidas = regras.listar();
        Long dono = escopo.dono();

        FinanceiroImportacao imp = new FinanceiroImportacao();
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
        LocalDate inicio = null;
        LocalDate fim = null;
        for (MovimentoExtrato m : movimentos) {
            inicio = inicio == null || m.data().isBefore(inicio) ? m.data() : inicio;
            fim = fim == null || m.data().isAfter(fim) ? m.data() : fim;
            String chave = chave(dono, m);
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
            String tipo = m.entrada() ? "ENTRADA" : "SAIDA";
            FinanceiroLancamento l = new FinanceiroLancamento();
            l.setCdRequisicao(requisicao);
            l.setDtCompetencia(competencia);
            l.setDtLancamento(m.data());
            Long categoria = CategorizadorExtrato.categoria(m, categorias, aprendidas).orElse(null);
            l.setIdCategoria(categoria != null ? categoria : aClassificar.computeIfAbsent(tipo, this::categoriaAClassificar));
            l.setIdPessoa(pessoa);
            l.setDsLancamento(descricao(m.descricao()));
            l.setVlLancamento(m.valor().abs());
            l.setInRealizado(true);
            l.setIdUsuarioCriacao(idUsuario);
            l.setIdImportacao(imp.getId());
            if (financeiro.inserirLancamento(l).isPresent()) {
                lancadas++;
                if (categoria == null) semCategoria++;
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
        importacoes.gravarTotais(imp);
        log.info("Extrato importado: formato={}, linhas={}, lancadas={}, repetidas={}, mesFechado={}",
                leitor.formato(), movimentos.size(), lancadas, repetidas, mesFechado);
        return FinanceiroImportacaoDto.de(importacoes.buscar(imp.getId()).orElse(imp));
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

    private Long pessoa(Long idPessoa) {
        List<FinanceiroPessoa> pessoas = financeiro.listarPessoas();
        if (idPessoa != null) {
            return pessoas.stream().filter(p -> idPessoa.equals(p.getId()) && !Boolean.FALSE.equals(p.getInAtivo()))
                    .findFirst().map(FinanceiroPessoa::getId).orElseThrow(() -> invalido("Pessoa não encontrada"));
        }
        return pessoas.stream().filter(p -> !Boolean.FALSE.equals(p.getInAtivo())).findFirst()
                .map(FinanceiroPessoa::getId).orElseThrow(() -> invalido("Cadastre uma pessoa antes de importar o extrato"));
    }

    /** "A classificar" de entrada ou de saída: usa a que existe ou cria, sem projeção (cd_projecao MANUAL). */
    private Long categoriaAClassificar(String tipo) {
        return financeiro.listarCategorias().stream()
                .filter(c -> tipo.equals(c.getCdTipo()) && A_CLASSIFICAR.equalsIgnoreCase(c.getNmCategoria()))
                .findFirst().map(FinanceiroCategoria::getId).orElseGet(() -> {
                    FinanceiroCategoria c = new FinanceiroCategoria();
                    c.setNmCategoria(A_CLASSIFICAR);
                    c.setCdTipo(tipo);
                    c.setCdProjecao(TipoProjecaoEnum.MANUAL.name());
                    c.setInFixa(false);
                    c.setNrOrdem(99);
                    c.setInAtivo(true);
                    return financeiro.inserirCategoria(c);
                });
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
