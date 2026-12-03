package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.RelatorioFotoDto;
import br.com.nord_tool_backend.dto.RelatorioFotograficoDto;
import br.com.nord_tool_backend.dto.RelatorioItemDto;
import br.com.nord_tool_backend.dto.RelatorioModeloDto;
import br.com.nord_tool_backend.dto.RelatorioModeloItemDto;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.exception.NegocioException;
import br.com.nord_tool_backend.form.RelatorioFotoForm;
import br.com.nord_tool_backend.form.RelatorioFotoPosicaoForm;
import br.com.nord_tool_backend.form.RelatorioFotograficoForm;
import br.com.nord_tool_backend.form.RelatorioItemForm;
import br.com.nord_tool_backend.form.RelatorioModeloForm;
import br.com.nord_tool_backend.form.RelatorioStatusForm;
import br.com.nord_tool_backend.form.RelatorioTrocaModeloForm;
import br.com.nord_tool_backend.dto.CronogramaEquipeDto;
import br.com.nord_tool_backend.dto.PessoaCronogramaDto;
import br.com.nord_tool_backend.exception.AcessoNegadoException;
import br.com.nord_tool_backend.repository.CronogramaEquipeRepository;
import br.com.nord_tool_backend.repository.CronogramaSemanalRepository;
import br.com.nord_tool_backend.repository.RelatorioFotograficoRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.RelatorioFotograficoService;
import br.com.nord_tool_backend.storage.ArmazenamentoService;
import br.com.nord_tool_backend.storage.ArquivoDownload;
import br.com.nord_tool_backend.storage.ArquivoValidador;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Relatório fotográfico: modelos (ADMIN do módulo), relatórios por fase (ESCRITA) e fotos no
 * armazenamento comum. Relatório concluído não muda até ser reaberto. Fotos não mexem na versão do relatório
 * (nrVersao protege cabeçalho e itens), para quem está editando o texto não levar 409 ao enviar foto.
 */
@Service
public class RelatorioFotograficoServiceImpl implements RelatorioFotograficoService {

    static final String RASCUNHO = "RASCUNHO";
    static final String CONCLUIDO = "CONCLUIDO";
    static final Set<String> FONTES = new HashSet<>(Arrays.asList("HELVETICA", "TIMES", "COURIER"));
    static final String FUNDO = "fundo";
    static final String ICONE = "icone";
    static final int MAX_FOTOS = 200;
    static final int MAX_COMPARTILHAMENTOS = 200;
    /** Mesmo limite do formulário do relatório. */
    static final int MAX_ITENS = 100;
    static final String MSG_CONFLITO = "O relatório mudou. Sincronize e tente novamente.";

    private final RelatorioFotograficoRepository repository;
    private final AutorizacaoService autorizacao;
    private final CronogramaSemanalRepository pessoas;
    private final CronogramaEquipeRepository equipes;
    private final ArmazenamentoService armazenamento;

    public RelatorioFotograficoServiceImpl(RelatorioFotograficoRepository repository, AutorizacaoService autorizacao,
                                           ArmazenamentoService armazenamento, CronogramaSemanalRepository pessoas,
                                           CronogramaEquipeRepository equipes) {
        this.repository = repository;
        this.autorizacao = autorizacao;
        this.armazenamento = armazenamento;
        this.pessoas = pessoas;
        this.equipes = equipes;
    }

    // ---------- modelos ----------

    @Override
    @Transactional(readOnly = true)
    public List<RelatorioModeloDto> listarModelos() {
        autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.LEITURA);
        Map<Long, List<RelatorioModeloItemDto>> itens = repository.listarItensDeModelos().stream()
                .collect(Collectors.groupingBy(RelatorioModeloItemDto::getIdModelo));
        List<RelatorioModeloDto> modelos = repository.listarModelos();
        modelos.forEach(m -> m.setItens(itens.getOrDefault(m.getId(), new ArrayList<>())));
        return modelos;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RelatorioModeloDto criarModelo(RelatorioModeloForm form) {
        autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.ADMIN);
        RelatorioModeloDto m = modeloDe(form);
        Long id = repository.inserirModelo(m);
        repository.substituirItensDoModelo(id, itensDoModelo(form.getItens()));
        return modelo(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RelatorioModeloDto alterarModelo(Long id, RelatorioModeloForm form) {
        autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.ADMIN);
        int versao = versaoObrigatoria(form.getNrVersao());
        modelo(id);
        RelatorioModeloDto m = modeloDe(form);
        m.setId(id);
        if (repository.alterarModelo(m, versao) == 0) throw new ConflitoException("O modelo mudou. Sincronize e tente novamente.");
        repository.substituirItensDoModelo(id, itensDoModelo(form.getItens()));
        return modelo(id);
    }

    // ---------- relatórios ----------

    @Override
    @Transactional(readOnly = true)
    public List<RelatorioFotograficoDto> listar() {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.LEITURA);
        return repository.listar(u.getId(), admin(u));
    }

    @Override
    @Transactional(readOnly = true)
    public RelatorioFotograficoDto detalhar(Long id) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.LEITURA);
        return completo(id, u);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RelatorioFotograficoDto criar(RelatorioFotograficoForm form) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.ESCRITA);
        RelatorioModeloDto modelo = form.getIdModelo() == null ? null : modelo(form.getIdModelo());
        if (modelo != null && Boolean.FALSE.equals(modelo.getInAtivo())) throw new EntradaInvalidaException("Este modelo está desativado");

        RelatorioFotograficoDto r = cabecalho(form);
        if (r.getCdLayout() == null) usarLayout(r, modelo == null ? "R2" : modelo.getCdLayout());
        r.setIdModelo(modelo == null ? null : modelo.getId());
        r.setIdAutor(u.getId());
        // v2: o relatório é de quem criou; não fica mais preso a uma obra/fase.
        Long id = repository.inserir(r, null);

        List<RelatorioItemForm> itens = form.getItens() == null ? new ArrayList<>() : form.getItens();
        if (itens.isEmpty() && modelo != null) {
            for (RelatorioModeloItemDto mi : modelo.getItens()) {
                repository.inserirItem(item(id, mi.getNrOrdem(), mi.getNmItem(), mi.getTxOrientacao(), null));
            }
        } else {
            int ordem = 1;
            for (RelatorioItemForm f : itens) {
                repository.inserirItem(item(id, ordem++, f.getNmItem().trim(), texto(f.getTxOrientacao()), texto(f.getTxResposta())));
            }
        }
        return completo(id, u);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RelatorioFotograficoDto alterar(Long id, RelatorioFotograficoForm form) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.ESCRITA);
        int versao = versaoObrigatoria(form.getNrVersao());
        RelatorioFotograficoDto atual = editavel(id, u);
        RelatorioFotograficoDto r = cabecalho(form);
        r.setId(id);
        if (r.getCdLayout() == null) usarLayout(r, atual.getCdLayout());
        if (repository.alterar(r, versao) == 0) throw new ConflitoException(MSG_CONFLITO);
        if (form.getItens() != null) sincronizarItens(id, form.getItens());
        return completo(id, u);
    }

    /**
     * v3: troca o modelo. Itens, observações e fotos ficam; se pedido, entram no fim os itens do modelo que o relatório
     * ainda não tem (comparando o nome sem maiúsculas e espaços) e o layout do modelo. Modelo desativado só vale se já
     * era o do relatório.
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public RelatorioFotograficoDto trocarModelo(Long id, RelatorioTrocaModeloForm form) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.ESCRITA);
        int versao = versaoObrigatoria(form.getNrVersao());
        RelatorioFotograficoDto atual = editavel(id, u);
        RelatorioModeloDto modelo = form.getIdModelo() == null ? null : modelo(form.getIdModelo());
        if (modelo != null && Boolean.FALSE.equals(modelo.getInAtivo()) && !modelo.getId().equals(atual.getIdModelo())) {
            throw new EntradaInvalidaException("Este modelo está desativado");
        }
        RelatorioFotograficoDto layout = new RelatorioFotograficoDto();
        usarLayout(layout, modelo != null && Boolean.TRUE.equals(form.getInUsarLayout()) ? modelo.getCdLayout() : atual.getCdLayout());
        if (repository.trocarModelo(id, modelo == null ? null : modelo.getId(), layout.getCdLayout(), layout.getNrFotosPagina(), versao) == 0) {
            throw new ConflitoException(MSG_CONFLITO);
        }
        if (modelo != null && Boolean.TRUE.equals(form.getInAdicionarItens())) adicionarItensDoModelo(id, modelo);
        return completo(id, u);
    }

    private void adicionarItensDoModelo(Long idRelatorio, RelatorioModeloDto modelo) {
        List<RelatorioItemDto> atuais = repository.listarItens(idRelatorio);
        Set<String> nomes = atuais.stream().map(i -> chaveDoItem(i.getNmItem())).collect(Collectors.toSet());
        int ordem = atuais.stream().mapToInt(i -> i.getNrOrdem() == null ? 0 : i.getNrOrdem()).max().orElse(0);
        for (RelatorioModeloItemDto mi : modelo.getItens()) {
            if (nomes.size() >= MAX_ITENS) break;
            if (!nomes.add(chaveDoItem(mi.getNmItem()))) continue;
            repository.inserirItem(item(idRelatorio, ++ordem, mi.getNmItem(), mi.getTxOrientacao(), null));
        }
    }

    static String chaveDoItem(String nome) {
        return nome == null ? "" : nome.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RelatorioFotograficoDto alterarStatus(Long id, RelatorioStatusForm form) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.ESCRITA);
        int versao = versaoObrigatoria(form.getNrVersao());
        String status = form.getCdStatus().trim().toUpperCase();
        if (!RASCUNHO.equals(status) && !CONCLUIDO.equals(status)) throw new EntradaInvalidaException("Status inválido");
        doDonoOuAdmin(id, u);
        if (repository.alterarStatus(id, status, versao) == 0) throw new ConflitoException(MSG_CONFLITO);
        return completo(id, u);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void excluir(Long id, Integer nrVersao) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.ESCRITA);
        int versao = versaoObrigatoria(nrVersao);
        doDonoOuAdmin(id, u);
        List<Long> arquivos = repository.listarFotos(id).stream().map(RelatorioFotoDto::getIdArquivo).collect(Collectors.toList());
        if (repository.deletar(id, versao) == 0) throw new ConflitoException(MSG_CONFLITO);
        apagarArquivos(arquivos);
    }

    // ---------- fotos ----------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RelatorioFotoDto adicionarFoto(Long idItem, String nome, byte[] bytes, String txLegenda) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.ESCRITA);
        Long idRelatorio = repository.relatorioDoItem(idItem).orElseThrow(() -> new NaoEncontradoException("Item não encontrado"));
        repository.bloquearPosicoesFotos(idRelatorio);
        editavel(idRelatorio, u);
        if (repository.listarFotos(idRelatorio).size() >= MAX_FOTOS) {
            throw new NegocioException("O relatório pode ter no máximo " + MAX_FOTOS + " fotos");
        }
        String legenda = texto(txLegenda);
        if (legenda != null && legenda.length() > 300) throw new EntradaInvalidaException("A legenda deve ter no máximo 300 caracteres");
        String contentType = ArquivoValidador.validarImagem(nome, bytes);
        Long idArquivo = armazenamento.salvar(nome, contentType, bytes);
        Long idFoto = repository.inserirFoto(idItem, idArquivo, legenda);
        return foto(idFoto);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RelatorioFotoDto alterarFoto(Long idFoto, RelatorioFotoForm form) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.ESCRITA);
        RelatorioFotoDto f = fotoNoEscopo(idFoto, u);
        if (form.getNrOrdem() != null) repository.bloquearPosicoesFotos(f.getIdRelatorio());
        editavel(f.getIdRelatorio(), u);
        repository.alterarFoto(idFoto, texto(form.getTxLegenda()), form.getNrOrdem());
        return foto(idFoto);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<RelatorioFotoDto> posicionarFoto(Long idFoto, RelatorioFotoPosicaoForm form) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.ESCRITA);
        RelatorioFotoDto inicial = fotoNoEscopo(idFoto, u);
        Long idRelatorio = inicial.getIdRelatorio();
        repository.bloquearPosicoesFotos(idRelatorio);
        editavel(idRelatorio, u);
        validarPosicao(form);

        List<RelatorioFotoDto> fotos = repository.listarFotos(idRelatorio);
        RelatorioFotoDto foto = fotos.stream().filter(f -> idFoto.equals(f.getId())).findFirst()
                .orElseThrow(() -> new NaoEncontradoException("Foto não encontrada"));
        List<RelatorioFotoDto> origem = fotosDoItem(fotos, foto.getIdItem());
        if (form.getIdItemDestino() == null) {
            int indice = origem.indexOf(foto);
            int alvo = indice + form.getDeslocamento();
            if (alvo < 0 || alvo >= origem.size()) return fotos;
            Collections.swap(origem, indice, alvo);
            salvarPosicoes(origem, foto.getIdItem());
        } else {
            moverParaItem(idRelatorio, foto, form.getIdItemDestino(), origem, fotos);
        }
        return repository.listarFotos(idRelatorio);
    }

    private static void validarPosicao(RelatorioFotoPosicaoForm form) {
        Integer passo = form.getDeslocamento();
        Long destino = form.getIdItemDestino();
        if ((passo == null) == (destino == null)) {
            throw new EntradaInvalidaException("Informe um deslocamento ou um item de destino");
        }
        if (passo != null && passo != -1 && passo != 1) {
            throw new EntradaInvalidaException("O deslocamento deve ser -1 ou 1");
        }
    }

    private void moverParaItem(Long idRelatorio, RelatorioFotoDto foto, Long idItemDestino,
                              List<RelatorioFotoDto> origem, List<RelatorioFotoDto> fotos) {
        if (idItemDestino.equals(foto.getIdItem())) return;
        if (repository.relatorioDoItem(idItemDestino).filter(idRelatorio::equals).isEmpty()) {
            throw new NaoEncontradoException("Item de destino não encontrado neste relatório");
        }
        List<RelatorioFotoDto> destino = fotosDoItem(fotos, idItemDestino);
        origem.remove(foto);
        destino.add(foto);
        salvarPosicoes(origem, foto.getIdItem());
        salvarPosicoes(destino, idItemDestino);
    }

    private static List<RelatorioFotoDto> fotosDoItem(List<RelatorioFotoDto> fotos, Long idItem) {
        return fotos.stream().filter(f -> idItem.equals(f.getIdItem()))
                .sorted(Comparator.comparing(RelatorioFotoDto::getNrOrdem).thenComparing(RelatorioFotoDto::getId))
                .collect(Collectors.toList());
    }

    private void salvarPosicoes(List<RelatorioFotoDto> fotos, Long idItem) {
        for (int i = 0; i < fotos.size(); i++) {
            RelatorioFotoDto f = fotos.get(i);
            if (!idItem.equals(f.getIdItem()) || !Integer.valueOf(i + 1).equals(f.getNrOrdem())) {
                repository.posicionarFoto(f.getId(), idItem, i + 1);
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void excluirFoto(Long idFoto) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.ESCRITA);
        RelatorioFotoDto f = fotoNoEscopo(idFoto, u);
        repository.bloquearPosicoesFotos(f.getIdRelatorio());
        editavel(f.getIdRelatorio(), u);
        repository.deletarFoto(idFoto);
        apagarArquivos(Collections.singletonList(f.getIdArquivo()));
    }

    @Override
    @Transactional(readOnly = true)
    public ArquivoDownload baixarFoto(Long idFoto) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.LEITURA);
        RelatorioFotoDto f = fotoNoEscopo(idFoto, u);
        // A versão (ETag) acompanha o arquivo: ao cortar/girar a foto troca de arquivo e o cache do navegador é renovado.
        return new ArquivoDownload(armazenamento.abrir(f.getIdArquivo()), f.getIdArquivo());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RelatorioFotoDto trocarImagemFoto(Long idFoto, String nome, byte[] bytes) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.ESCRITA);
        RelatorioFotoDto f = fotoNoEscopo(idFoto, u);
        editavel(f.getIdRelatorio(), u);
        String contentType = ArquivoValidador.validarImagem(nome, bytes);
        Long novo = armazenamento.salvar(nome, contentType, bytes);
        repository.trocarImagemFoto(idFoto, novo);
        apagarArquivos(java.util.Collections.singletonList(f.getIdArquivo()));
        return foto(idFoto);
    }

    // ---------- compartilhamento (v2) ----------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RelatorioFotograficoDto compartilhar(Long id, List<Long> idsUsuarios) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.ESCRITA);
        RelatorioFotograficoDto r = doDonoOuAdmin(id, u);
        Set<Long> destinos = new java.util.LinkedHashSet<>();
        for (Long d : idsUsuarios == null ? new ArrayList<Long>() : idsUsuarios) {
            if (d != null && !d.equals(r.getIdAutor())) destinos.add(d);
        }
        if (destinos.size() > MAX_COMPARTILHAMENTOS) {
            throw new EntradaInvalidaException("Compartilhe com no máximo " + MAX_COMPARTILHAMENTOS + " pessoas");
        }
        if (!destinos.isEmpty() && pessoas.contarUsuariosAtivos(destinos) != destinos.size()) {
            throw new EntradaInvalidaException("Há pessoas inativas ou inexistentes na lista");
        }
        repository.compartilhar(id, new ArrayList<>(destinos));
        return completo(id, u);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PessoaCronogramaDto> pessoas() {
        autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.LEITURA);
        return pessoas.listarPessoas();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CronogramaEquipeDto> equipes() {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.LEITURA);
        return equipes.listar(null, u.getId(), admin(u)).stream().map(CronogramaEquipeServiceImpl::dto).collect(Collectors.toList());
    }

    // ---------- imagens do modelo ----------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RelatorioModeloDto salvarImagemModelo(Long idModelo, String tipo, String nome, byte[] bytes) {
        autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.ADMIN);
        boolean fundo = ehFundo(tipo);
        RelatorioModeloDto m = modelo(idModelo);
        String contentType = ArquivoValidador.validarImagem(nome, bytes);
        Long novo = armazenamento.salvar(nome, contentType, bytes);
        repository.alterarImagemModelo(idModelo, fundo, novo);
        Long antigo = fundo ? m.getIdArquivoFundo() : m.getIdArquivoIcone();
        if (antigo != null) apagarArquivos(java.util.Collections.singletonList(antigo));
        return modelo(idModelo);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RelatorioModeloDto removerImagemModelo(Long idModelo, String tipo) {
        autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.ADMIN);
        boolean fundo = ehFundo(tipo);
        RelatorioModeloDto m = modelo(idModelo);
        Long antigo = fundo ? m.getIdArquivoFundo() : m.getIdArquivoIcone();
        repository.alterarImagemModelo(idModelo, fundo, null);
        if (antigo != null) apagarArquivos(java.util.Collections.singletonList(antigo));
        return modelo(idModelo);
    }

    @Override
    @Transactional(readOnly = true)
    public ArquivoDownload baixarImagemModelo(Long idModelo, String tipo) {
        autorizacao.exigir(Modulo.RELATORIO_FOTOGRAFICO, Acao.LEITURA);
        boolean fundo = ehFundo(tipo);
        RelatorioModeloDto m = modelo(idModelo);
        Long id = fundo ? m.getIdArquivoFundo() : m.getIdArquivoIcone();
        if (id == null) throw new NaoEncontradoException("O modelo não tem essa imagem");
        return new ArquivoDownload(armazenamento.abrir(id), id);
    }

    // ---------- apoio ----------

    /** Itens: com id existente são atualizados, sem id são criados, os que sumiram da lista são excluídos (com fotos). */
    private void sincronizarItens(Long idRelatorio, List<RelatorioItemForm> lista) {
        List<RelatorioItemDto> atuais = repository.listarItens(idRelatorio);
        Set<Long> idsAtuais = atuais.stream().map(RelatorioItemDto::getId).collect(Collectors.toSet());
        Set<Long> mantidos = new HashSet<>();
        for (RelatorioItemForm f : lista) {
            if (f.getId() != null && !idsAtuais.contains(f.getId())) throw new EntradaInvalidaException("Item não pertence a este relatório");
            if (f.getId() != null && !mantidos.add(f.getId())) throw new EntradaInvalidaException("Item repetido na lista");
        }
        List<RelatorioFotoDto> fotos = repository.listarFotos(idRelatorio);
        List<Long> arquivos = new ArrayList<>();
        for (RelatorioItemDto a : atuais) {
            if (mantidos.contains(a.getId())) continue;
            fotos.stream().filter(ft -> a.getId().equals(ft.getIdItem())).forEach(ft -> arquivos.add(ft.getIdArquivo()));
            repository.deletarItem(a.getId(), idRelatorio);
        }
        int ordem = 1;
        for (RelatorioItemForm f : lista) {
            RelatorioItemDto i = item(idRelatorio, ordem++, f.getNmItem().trim(), texto(f.getTxOrientacao()), texto(f.getTxResposta()));
            if (f.getId() == null) {
                repository.inserirItem(i);
            } else {
                i.setId(f.getId());
                repository.alterarItem(i);
            }
        }
        apagarArquivos(arquivos);
    }

    /**
     * Apaga os arquivos depois que as linhas que apontam para eles saíram. Na mesma transação: no provedor
     * Postgres o rollback desfaz tudo junto (mesmo padrão dos comprovantes da Caixinha).
     */
    private void apagarArquivos(List<Long> ids) {
        ids.forEach(armazenamento::apagar);
    }

    private RelatorioFotograficoDto completo(Long id, UsuarioAutenticado u) {
        RelatorioFotograficoDto r = relatorio(id, u);
        List<RelatorioItemDto> itens = repository.listarItens(id);
        Map<Long, List<RelatorioFotoDto>> fotos = repository.listarFotos(id).stream()
                .collect(Collectors.groupingBy(RelatorioFotoDto::getIdItem));
        itens.forEach(i -> i.setFotos(fotos.getOrDefault(i.getId(), new ArrayList<>())));
        r.setItens(itens);
        return r;
    }

    /** O relatório, se a pessoa o enxerga: é dela, foi compartilhado com ela ou ela é administradora do módulo. */
    private RelatorioFotograficoDto relatorio(Long id, UsuarioAutenticado u) {
        return repository.buscar(id, u.getId(), admin(u)).orElseThrow(() -> new NaoEncontradoException("Relatório não encontrado"));
    }

    /** Compartilhado comigo é só leitura: altera quem criou ou o administrador do módulo. */
    private RelatorioFotograficoDto doDonoOuAdmin(Long id, UsuarioAutenticado u) {
        RelatorioFotograficoDto r = relatorio(id, u);
        if (!Boolean.TRUE.equals(r.getInProprio()) && !admin(u)) {
            throw new AcessoNegadoException("Só quem criou o relatório pode alterá-lo. Ele foi compartilhado com você só para ver.");
        }
        return r;
    }

    private static boolean admin(UsuarioAutenticado u) {
        return u.acao(Modulo.RELATORIO_FOTOGRAFICO).atende(Acao.ADMIN);
    }

    private RelatorioFotograficoDto editavel(Long id, UsuarioAutenticado u) {
        RelatorioFotograficoDto r = doDonoOuAdmin(id, u);
        if (CONCLUIDO.equals(r.getCdStatus())) throw new NegocioException("Relatório concluído. Reabra para editar.");
        return r;
    }

    /** A foto só é vista por quem enxerga o relatório. */
    private RelatorioFotoDto fotoNoEscopo(Long idFoto, UsuarioAutenticado u) {
        RelatorioFotoDto f = repository.buscarFoto(idFoto).orElseThrow(() -> new NaoEncontradoException("Foto não encontrada"));
        relatorio(f.getIdRelatorio(), u);
        return f;
    }

    private RelatorioFotoDto foto(Long idFoto) {
        return repository.buscarFoto(idFoto).orElseThrow(() -> new NaoEncontradoException("Foto não encontrada"));
    }

    private RelatorioModeloDto modelo(Long id) {
        Map<Long, List<RelatorioModeloItemDto>> itens = repository.listarItensDeModelos().stream()
                .filter(i -> id.equals(i.getIdModelo()))
                .collect(Collectors.groupingBy(RelatorioModeloItemDto::getIdModelo));
        RelatorioModeloDto m = repository.listarModelos().stream().filter(x -> id.equals(x.getId())).findFirst()
                .orElseThrow(() -> new NaoEncontradoException("Modelo não encontrado"));
        m.setItens(itens.getOrDefault(id, new ArrayList<>()));
        return m;
    }

    private static RelatorioModeloDto modeloDe(RelatorioModeloForm f) {
        RelatorioModeloDto m = new RelatorioModeloDto();
        m.setNmModelo(f.getNmModelo().trim());
        m.setTxDescricao(texto(f.getTxDescricao()));
        String layout = RelatorioLayouts.resolver(f.getCdLayout(), f.getNrFotosPagina());
        m.setCdLayout(layout == null ? "R2" : layout);
        m.setNrFotosPagina(RelatorioLayouts.FOTOS.get(m.getCdLayout()));
        String fonte = f.getCdFonte() == null || f.getCdFonte().trim().isEmpty() ? "HELVETICA" : f.getCdFonte().trim().toUpperCase();
        if (!FONTES.contains(fonte)) throw new EntradaInvalidaException("Fonte inválida");
        m.setCdFonte(fonte);
        m.setInCabecalho(f.getInCabecalho() == null || f.getInCabecalho());
        int opacidade = f.getNrOpacidadeFundo() == null ? 12 : f.getNrOpacidadeFundo();
        if (opacidade < 3 || opacidade > 60) throw new EntradaInvalidaException("A opacidade do fundo deve ficar entre 3% e 60%");
        m.setNrOpacidadeFundo(opacidade);
        m.setInAtivo(f.getInAtivo() == null || f.getInAtivo());
        return m;
    }

    private static List<RelatorioModeloItemDto> itensDoModelo(List<RelatorioItemForm> lista) {
        List<RelatorioModeloItemDto> itens = new ArrayList<>();
        int ordem = 1;
        for (RelatorioItemForm f : lista == null ? new ArrayList<RelatorioItemForm>() : lista) {
            RelatorioModeloItemDto i = new RelatorioModeloItemDto();
            i.setNrOrdem(ordem++);
            i.setNmItem(f.getNmItem().trim());
            i.setTxOrientacao(texto(f.getTxOrientacao()));
            itens.add(i);
        }
        return itens;
    }

    private static RelatorioFotograficoDto cabecalho(RelatorioFotograficoForm f) {
        RelatorioFotograficoDto r = new RelatorioFotograficoDto();
        r.setNmTitulo(f.getNmTitulo().trim());
        r.setNmLocal(texto(f.getNmLocal()));
        r.setDtRelatorio(f.getDtRelatorio());
        String layout = RelatorioLayouts.resolver(f.getCdLayout(), f.getNrFotosPagina());
        if (layout != null) usarLayout(r, layout);
        return r;
    }

    private static RelatorioItemDto item(Long idRelatorio, int ordem, String nome, String orientacao, String resposta) {
        RelatorioItemDto i = new RelatorioItemDto();
        i.setIdRelatorio(idRelatorio);
        i.setNrOrdem(ordem);
        i.setNmItem(nome);
        i.setTxOrientacao(orientacao);
        i.setTxResposta(resposta);
        return i;
    }

    private static void usarLayout(RelatorioFotograficoDto r, String layout) {
        String codigo = RelatorioLayouts.FOTOS.containsKey(layout) ? layout : "R2";
        r.setCdLayout(codigo);
        r.setNrFotosPagina(RelatorioLayouts.FOTOS.get(codigo));
    }

    private static boolean ehFundo(String tipo) {
        if (FUNDO.equals(tipo)) return true;
        if (ICONE.equals(tipo)) return false;
        throw new EntradaInvalidaException("Tipo de imagem inválido (use fundo ou icone)");
    }

    private static String texto(String s) {
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }

    private static int versaoObrigatoria(Integer nrVersao) {
        if (nrVersao == null) throw new EntradaInvalidaException("Informe a versão (nrVersao)");
        return nrVersao;
    }
}
