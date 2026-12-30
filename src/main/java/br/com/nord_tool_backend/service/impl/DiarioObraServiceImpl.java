package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.DiarioObraDto;
import br.com.nord_tool_backend.dto.DiarioObraEventoDto;
import br.com.nord_tool_backend.dto.DiarioObraFotoDto;
import br.com.nord_tool_backend.dto.ObraSemDiarioDto;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.DiarioObraForm;
import br.com.nord_tool_backend.form.DiarioObraFotoForm;
import br.com.nord_tool_backend.form.DiarioObraOrdemForm;
import br.com.nord_tool_backend.form.DiarioObraReaberturaForm;
import br.com.nord_tool_backend.repository.DiarioObraRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AcessoService;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.ContextoFaseService;
import br.com.nord_tool_backend.service.DiarioObraService;
import br.com.nord_tool_backend.service.NotificacaoService;
import br.com.nord_tool_backend.storage.ArmazenamentoService;
import br.com.nord_tool_backend.storage.ArquivoDownload;
import br.com.nord_tool_backend.storage.ArquivoValidador;
import lombok.extern.log4j.Log4j2;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.text.Normalizer;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Diário de obra (FUNC-09): um dia por obra (cabeçalho X-Obra), com fotos legendadas. Fechar o dia guarda o PDF
 * gerado na tela (padrão do Relatório fotográfico) e trava o dia; só o ADMIN do módulo reabre, com motivo.
 * v2: histórico do dia (abertura, fechamentos e reaberturas, com os PDFs anteriores guardados), limite de dias para
 * trás, ordem das fotos, busca no resumo e nas legendas e o lembrete do fim da tarde.
 */
@Log4j2
@Service
public class DiarioObraServiceImpl implements DiarioObraService {

    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    static final String ABERTO = "ABERTO";
    static final String FECHADO = "FECHADO";
    static final int MAX_FOTOS = 40;
    static final int MAX_DIAS_PERIODO = 366;
    static final String MSG_NAO_ENCONTRADO = "Dia do diário não encontrado nesta obra.";
    /** Quem tem ESCRITA abre dias até esta quantidade de dias para trás; o ADMIN do diário abre qualquer data. */
    static final int MAX_DIAS_RETROATIVOS = 7;
    static final String MSG_RETROATIVO = "Só dá para registrar um dia até " + MAX_DIAS_RETROATIVOS
            + " dias para trás. Peça a um administrador do diário para abrir uma data mais antiga.";
    static final String EVENTO_ABERTO = "ABERTO";
    static final String EVENTO_FECHADO = "FECHADO";
    static final String EVENTO_REABERTO = "REABERTO";
    static final int MAX_MOTIVO = 500;
    static final int MAX_BUSCA = 100;
    /** O lembrete vale para as obras que registraram algum dia nesta quantidade de dias (as que usam o diário). */
    static final int DIAS_OBRA_EM_USO = 30;

    private final DiarioObraRepository repository;
    private final AutorizacaoService autorizacao;
    private final ContextoFaseService contexto;
    private final ArmazenamentoService armazenamento;
    private final AcessoService acessos;
    private final NotificacaoService notificacoes;
    private final Clock clock;

    public DiarioObraServiceImpl(DiarioObraRepository repository, AutorizacaoService autorizacao, ContextoFaseService contexto,
                                 ArmazenamentoService armazenamento, AcessoService acessos, NotificacaoService notificacoes, Clock clock) {
        this.repository = repository;
        this.autorizacao = autorizacao;
        this.contexto = contexto;
        this.armazenamento = armazenamento;
        this.acessos = acessos;
        this.notificacoes = notificacoes;
        this.clock = clock;
    }

    private LocalDate hoje() {
        return LocalDate.now(clock.withZone(FUSO));
    }

    private static String texto(String s, int max, String campo) {
        if (s == null) return null;
        String t = s.trim();
        if (t.isEmpty()) return null;
        if (t.length() > max) throw new EntradaInvalidaException(campo + " deve ter no máximo " + max + " caracteres");
        return t;
    }

    private static boolean adminDoDiario(UsuarioAutenticado u) {
        Acao a = u.acao(Modulo.DIARIO_OBRA);
        return a != null && a.atende(Acao.ADMIN);
    }

    private DiarioObraDto dia(Long obra, Long id) {
        return repository.buscar(obra, id).orElseThrow(() -> new NaoEncontradoException(MSG_NAO_ENCONTRADO));
    }

    private static void aberto(DiarioObraDto d) {
        if (!ABERTO.equals(d.getCdStatus())) throw new NegocioException("O dia já foi fechado. Peça a um administrador do diário para reabrir.");
    }

    private DiarioObraDto completo(Long obra, Long id) {
        DiarioObraDto d = dia(obra, id);
        d.setFotos(repository.fotos(Collections.singletonList(id)));
        d.setEventos(historico(d, repository.eventos(id)));
        return d;
    }

    /**
     * Histórico do dia. Um dia de antes do histórico (v1) ganha as linhas que faltam a partir dele mesmo: a abertura
     * (quem criou) e, se está fechado, o fechamento atual. Cada PDF recebe a versão (1, 2…) na primeira linha que o traz.
     */
    static List<DiarioObraEventoDto> historico(DiarioObraDto d, List<DiarioObraEventoDto> doBanco) {
        List<DiarioObraEventoDto> linhas = new ArrayList<>(doBanco);
        if (linhas.stream().noneMatch(e -> EVENTO_ABERTO.equals(e.getCdEvento()))) {
            linhas.add(0, sintetico(d, EVENTO_ABERTO, d.getIdUsuarioCriacao(), d.getNmCriacao(), d.getDhCriacao(), null));
        }
        boolean ultimoEFechamento = !linhas.isEmpty() && EVENTO_FECHADO.equals(linhas.get(linhas.size() - 1).getCdEvento());
        if (FECHADO.equals(d.getCdStatus()) && !ultimoEFechamento) {
            linhas.add(sintetico(d, EVENTO_FECHADO, null, d.getNmFechamento(), d.getDhFechamento(), d.getIdArquivoPdf()));
        }
        Map<Long, Integer> versoes = new HashMap<>();
        for (DiarioObraEventoDto e : linhas) {
            Long pdf = e.getIdArquivoPdf();
            if (pdf != null && !versoes.containsKey(pdf)) {
                versoes.put(pdf, versoes.size() + 1);
                e.setNrVersaoPdf(versoes.get(pdf));
            }
        }
        return linhas;
    }

    private static DiarioObraEventoDto sintetico(DiarioObraDto d, String cd, Long idUsuario, String nome, java.time.LocalDateTime quando, Long pdf) {
        DiarioObraEventoDto e = new DiarioObraEventoDto();
        e.setIdDiario(d.getId());
        e.setCdEvento(cd);
        e.setIdUsuario(idUsuario);
        e.setNmUsuario(nome);
        e.setDhEvento(quando);
        e.setIdArquivoPdf(pdf);
        return e;
    }

    /** Texto da busca como padrão do ILIKE: sem acento (o banco tira os acentos com TRANSLATE) e com os curingas escapados. */
    static String padraoBusca(String q) {
        if (q == null) return null;
        String t = q.trim().replaceAll("\\s+", " ");
        if (t.isEmpty()) return null;
        if (t.length() > MAX_BUSCA) throw new EntradaInvalidaException("A busca deve ter no máximo " + MAX_BUSCA + " caracteres");
        String semAcento = Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
        return "%" + semAcento.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    /** A foto, se o dia dela é da obra escolhida. */
    private DiarioObraFotoDto fotoDaObra(Long obra, Long idFoto) {
        DiarioObraFotoDto f = repository.foto(idFoto).orElseThrow(() -> new NaoEncontradoException("Foto não encontrada"));
        dia(obra, f.getIdDiario());
        return f;
    }

    @Override
    @Transactional(readOnly = true)
    public List<DiarioObraDto> listar(LocalDate de, LocalDate ate, String q) {
        autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.LEITURA);
        return repository.listar(contexto.obraEscolhida(), de, ate, padraoBusca(q));
    }

    @Override
    @Transactional(readOnly = true)
    public List<DiarioObraDto> periodo(LocalDate de, LocalDate ate) {
        autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.LEITURA);
        if (de == null || ate == null) throw new EntradaInvalidaException("Informe o início e o fim do período");
        if (ate.isBefore(de)) throw new EntradaInvalidaException("O fim do período vem antes do início");
        if (ChronoUnit.DAYS.between(de, ate) >= MAX_DIAS_PERIODO) throw new EntradaInvalidaException("Escolha no máximo " + MAX_DIAS_PERIODO + " dias");
        List<DiarioObraDto> dias = new ArrayList<>(repository.listar(contexto.obraEscolhida(), de, ate, null));
        Collections.reverse(dias);
        Map<Long, List<DiarioObraFotoDto>> fotos = repository.fotos(dias.stream().map(DiarioObraDto::getId).collect(Collectors.toList()))
                .stream().collect(Collectors.groupingBy(DiarioObraFotoDto::getIdDiario));
        dias.forEach(d -> d.setFotos(fotos.getOrDefault(d.getId(), List.of())));
        return dias;
    }

    @Override
    @Transactional(readOnly = true)
    public DiarioObraDto abrir(Long id) {
        autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.LEITURA);
        return completo(contexto.obraEscolhida(), id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DiarioObraDto abrirDia(DiarioObraForm form) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        LocalDate dia = form.getDtDia() == null ? hoje() : form.getDtDia();
        if (dia.isAfter(hoje())) throw new EntradaInvalidaException("Esse dia ainda não chegou");
        String resumo = texto(form.getTxResumo(), 2000, "O resumo");
        Optional<Long> existente = repository.doDia(obra, dia);
        if (existente.isPresent()) return completo(obra, existente.get());
        if (dia.isBefore(hoje().minusDays(MAX_DIAS_RETROATIVOS)) && !adminDoDiario(u)) throw new EntradaInvalidaException(MSG_RETROATIVO);
        Optional<Long> novo = repository.inserir(obra, dia, resumo, u.getId());
        novo.ifPresent(id -> repository.inserirEvento(id, EVENTO_ABERTO, u.getId(), null, null));
        Long id = novo.or(() -> repository.doDia(obra, dia))
                .orElseThrow(() -> new ConflitoException("Não foi possível abrir o dia. Tente de novo."));
        return completo(obra, id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DiarioObraDto alterarResumo(Long id, DiarioObraForm form) {
        autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        aberto(dia(obra, id));
        repository.alterarResumo(id, texto(form.getTxResumo(), 2000, "O resumo"));
        return completo(obra, id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DiarioObraFotoDto adicionarFoto(Long id, String nome, byte[] bytes, String legenda) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        DiarioObraDto d = dia(obra, id);
        aberto(d);
        if (d.getQtFotos() != null && d.getQtFotos() >= MAX_FOTOS) throw new NegocioException("O dia pode ter no máximo " + MAX_FOTOS + " fotos");
        String txLegenda = texto(legenda, 300, "A legenda");
        String contentType = ArquivoValidador.validarImagem(nome, bytes);
        Long idArquivo = armazenamento.salvar(nome, contentType, bytes);
        Long idFoto = repository.inserirFoto(id, idArquivo, txLegenda, u.getId());
        return repository.foto(idFoto).orElseThrow(() -> new NaoEncontradoException("Foto não encontrada"));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DiarioObraFotoDto alterarFoto(Long idFoto, DiarioObraFotoForm form) {
        autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        DiarioObraFotoDto f = fotoDaObra(obra, idFoto);
        aberto(dia(obra, f.getIdDiario()));
        int ordem = form.getNrOrdem() == null ? f.getNrOrdem() : form.getNrOrdem();
        repository.alterarFoto(idFoto, texto(form.getTxLegenda(), 300, "A legenda"), ordem);
        return repository.foto(idFoto).orElseThrow(() -> new NaoEncontradoException("Foto não encontrada"));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void excluirFoto(Long idFoto) {
        autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        DiarioObraFotoDto f = fotoDaObra(obra, idFoto);
        aberto(dia(obra, f.getIdDiario()));
        repository.excluirFoto(idFoto);
        armazenamento.apagar(f.getIdArquivo());
    }

    @Override
    @Transactional(readOnly = true)
    public ArquivoDownload baixarFoto(Long idFoto) {
        autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.LEITURA);
        DiarioObraFotoDto f = fotoDaObra(contexto.obraEscolhida(), idFoto);
        return new ArquivoDownload(armazenamento.abrir(f.getIdArquivo()), f.getIdArquivo());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DiarioObraDto fechar(Long id, String nome, byte[] pdf) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        DiarioObraDto d = dia(obra, id);
        aberto(d);
        if (d.getQtFotos() == null || d.getQtFotos() == 0) throw new NegocioException("Registre ao menos uma foto antes de fechar o dia");
        String contentType = ArquivoValidador.validarPdf(nome, pdf);
        Long idArquivo = armazenamento.salvar(nome, contentType, pdf);
        if (repository.fechar(id, idArquivo, u.getId()) == 0) {
            armazenamento.apagar(idArquivo);
            throw new ConflitoException("Outra pessoa fechou este dia agora há pouco. Recarregue.");
        }
        repository.inserirEvento(id, EVENTO_FECHADO, u.getId(), null, idArquivo);
        return completo(obra, id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DiarioObraDto reabrir(Long id, DiarioObraReaberturaForm form) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.ADMIN);
        Long obra = contexto.obraEscolhida();
        DiarioObraDto d = dia(obra, id);
        if (!FECHADO.equals(d.getCdStatus())) return completo(obra, id);
        String motivo = texto(form == null ? null : form.getTxMotivo(), MAX_MOTIVO, "O motivo");
        if (motivo == null) throw new EntradaInvalidaException("Escreva o motivo de reabrir o dia");
        // O PDF que valia não é apagado: fica ligado à reabertura e aparece no histórico como versão anterior.
        if (repository.reabrir(id) > 0) repository.inserirEvento(id, EVENTO_REABERTO, u.getId(), motivo, d.getIdArquivoPdf());
        return completo(obra, id);
    }

    @Override
    @Transactional(readOnly = true)
    public ArquivoDownload baixarPdf(Long id) {
        autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.LEITURA);
        DiarioObraDto d = dia(contexto.obraEscolhida(), id);
        if (d.getIdArquivoPdf() == null) throw new NaoEncontradoException("O PDF sai quando o dia é fechado");
        return new ArquivoDownload(armazenamento.abrir(d.getIdArquivoPdf()), d.getIdArquivoPdf());
    }

    @Override
    @Transactional(readOnly = true)
    public ArquivoDownload baixarPdfDoEvento(Long id, Long idEvento) {
        autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.LEITURA);
        dia(contexto.obraEscolhida(), id);
        Long pdf = repository.eventos(id).stream()
                .filter(e -> Objects.equals(e.getId(), idEvento) && e.getIdArquivoPdf() != null)
                .map(DiarioObraEventoDto::getIdArquivoPdf).findFirst()
                .orElseThrow(() -> new NaoEncontradoException("Esse PDF não está no histórico do dia"));
        return new ArquivoDownload(armazenamento.abrir(pdf), pdf);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DiarioObraDto ordenarFotos(Long id, DiarioObraOrdemForm form) {
        autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        aberto(dia(obra, id));
        List<Long> ids = form == null || form.getIds() == null ? Collections.emptyList() : form.getIds();
        Set<Long> doDia = repository.fotos(Collections.singletonList(id)).stream().map(DiarioObraFotoDto::getId).collect(Collectors.toSet());
        if (ids.size() != doDia.size() || ids.contains(null) || new HashSet<>(ids).size() != ids.size() || !doDia.containsAll(ids)) {
            throw new ConflitoException("As fotos do dia mudaram. Recarregue e tente de novo.");
        }
        if (!ids.isEmpty()) repository.ordenarFotos(id, ids);
        return completo(obra, id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void excluir(Long id) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        DiarioObraDto d = dia(obra, id);
        aberto(d);
        if (!u.getId().equals(d.getIdUsuarioCriacao())) autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.ADMIN);
        List<DiarioObraFotoDto> fotos = repository.fotos(Collections.singletonList(id));
        Set<Long> pdfs = repository.eventos(id).stream().map(DiarioObraEventoDto::getIdArquivoPdf).filter(Objects::nonNull)
                .collect(Collectors.toCollection(java.util.LinkedHashSet::new));
        repository.excluir(id);
        fotos.forEach(f -> armazenamento.apagar(f.getIdArquivo()));
        // Apagar o dia apaga também os PDFs guardados no histórico (o dia aberto não tem PDF atual).
        pdfs.forEach(armazenamento::apagar);
    }

    @Override
    @Scheduled(cron = "${nord-tool.diario-obra.lembrete-cron:0 0 17 * * MON-FRI}", zone = "America/Sao_Paulo")
    public void lembrarDiaSemRegistro() {
        try {
            LocalDate hoje = hoje();
            List<ObraSemDiarioDto> obras = repository.obrasSemRegistro(hoje, hoje.minusDays(DIAS_OBRA_EM_USO));
            if (obras.isEmpty()) return;
            Set<Long> podemRegistrar = acessos.ativosComAcesso(Modulo.DIARIO_OBRA, Acao.ESCRITA);
            for (ObraSemDiarioDto o : obras) {
                List<Long> pessoas = repository.pessoasDaObra(o.getIdObra()).stream().filter(podemRegistrar::contains).collect(Collectors.toList());
                if (!pessoas.isEmpty()) notificacoes.diarioSemRegistro(o.getIdObra(), o.getNmObra(), hoje, pessoas);
            }
        } catch (RuntimeException e) {
            log.warn("Diário de obra: lembrete do dia sem registro não enviado: {}", e.getMessage());
        }
    }
}
