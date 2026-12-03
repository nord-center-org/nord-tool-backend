package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.DiarioObraDto;
import br.com.nord_tool_backend.dto.DiarioObraFotoDto;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.DiarioObraForm;
import br.com.nord_tool_backend.form.DiarioObraFotoForm;
import br.com.nord_tool_backend.repository.DiarioObraRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.ContextoFaseService;
import br.com.nord_tool_backend.service.DiarioObraService;
import br.com.nord_tool_backend.storage.ArmazenamentoService;
import br.com.nord_tool_backend.storage.ArquivoDownload;
import br.com.nord_tool_backend.storage.ArquivoValidador;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Diário de obra (FUNC-09): um dia por obra (cabeçalho X-Obra), com fotos legendadas. Fechar o dia guarda o PDF
 * gerado na tela (padrão do Relatório fotográfico) e trava o dia; só o ADMIN do módulo reabre.
 */
@Service
public class DiarioObraServiceImpl implements DiarioObraService {

    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    static final String ABERTO = "ABERTO";
    static final String FECHADO = "FECHADO";
    static final int MAX_FOTOS = 40;
    static final int MAX_DIAS_PERIODO = 366;
    static final String MSG_NAO_ENCONTRADO = "Dia do diário não encontrado nesta obra.";

    private final DiarioObraRepository repository;
    private final AutorizacaoService autorizacao;
    private final ContextoFaseService contexto;
    private final ArmazenamentoService armazenamento;
    private final Clock clock;

    public DiarioObraServiceImpl(DiarioObraRepository repository, AutorizacaoService autorizacao, ContextoFaseService contexto,
                                 ArmazenamentoService armazenamento, Clock clock) {
        this.repository = repository;
        this.autorizacao = autorizacao;
        this.contexto = contexto;
        this.armazenamento = armazenamento;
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

    private DiarioObraDto dia(Long obra, Long id) {
        return repository.buscar(obra, id).orElseThrow(() -> new NaoEncontradoException(MSG_NAO_ENCONTRADO));
    }

    private static void aberto(DiarioObraDto d) {
        if (!ABERTO.equals(d.getCdStatus())) throw new NegocioException("O dia já foi fechado. Peça a um administrador do diário para reabrir.");
    }

    private DiarioObraDto completo(Long obra, Long id) {
        DiarioObraDto d = dia(obra, id);
        d.setFotos(repository.fotos(Collections.singletonList(id)));
        return d;
    }

    /** A foto, se o dia dela é da obra escolhida. */
    private DiarioObraFotoDto fotoDaObra(Long obra, Long idFoto) {
        DiarioObraFotoDto f = repository.foto(idFoto).orElseThrow(() -> new NaoEncontradoException("Foto não encontrada"));
        dia(obra, f.getIdDiario());
        return f;
    }

    @Override
    public List<DiarioObraDto> listar(LocalDate de, LocalDate ate) {
        autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.LEITURA);
        return repository.listar(contexto.obraEscolhida(), de, ate);
    }

    @Override
    public List<DiarioObraDto> periodo(LocalDate de, LocalDate ate) {
        autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.LEITURA);
        if (de == null || ate == null) throw new EntradaInvalidaException("Informe o início e o fim do período");
        if (ate.isBefore(de)) throw new EntradaInvalidaException("O fim do período vem antes do início");
        if (ChronoUnit.DAYS.between(de, ate) >= MAX_DIAS_PERIODO) throw new EntradaInvalidaException("Escolha no máximo " + MAX_DIAS_PERIODO + " dias");
        List<DiarioObraDto> dias = new ArrayList<>(repository.listar(contexto.obraEscolhida(), de, ate));
        Collections.reverse(dias);
        Map<Long, List<DiarioObraFotoDto>> fotos = repository.fotos(dias.stream().map(DiarioObraDto::getId).collect(Collectors.toList()))
                .stream().collect(Collectors.groupingBy(DiarioObraFotoDto::getIdDiario));
        dias.forEach(d -> d.setFotos(fotos.getOrDefault(d.getId(), List.of())));
        return dias;
    }

    @Override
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
        Long id = repository.doDia(obra, dia)
                .or(() -> repository.inserir(obra, dia, resumo, u.getId()))
                .or(() -> repository.doDia(obra, dia))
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
        return completo(obra, id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DiarioObraDto reabrir(Long id) {
        autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.ADMIN);
        Long obra = contexto.obraEscolhida();
        DiarioObraDto d = dia(obra, id);
        if (!FECHADO.equals(d.getCdStatus())) return completo(obra, id);
        repository.reabrir(id);
        if (d.getIdArquivoPdf() != null) armazenamento.apagar(d.getIdArquivoPdf());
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
    @Transactional(rollbackFor = Exception.class)
    public void excluir(Long id) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        DiarioObraDto d = dia(obra, id);
        aberto(d);
        if (!u.getId().equals(d.getIdUsuarioCriacao())) autorizacao.exigir(Modulo.DIARIO_OBRA, Acao.ADMIN);
        List<DiarioObraFotoDto> fotos = repository.fotos(Collections.singletonList(id));
        repository.excluir(id);
        fotos.forEach(f -> armazenamento.apagar(f.getIdArquivo()));
    }
}
