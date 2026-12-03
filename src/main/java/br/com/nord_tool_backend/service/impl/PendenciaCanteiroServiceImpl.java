package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.PendenciaCanteiroDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.repository.PendenciaCanteiroRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.ContextoFaseService;
import br.com.nord_tool_backend.service.PendenciaCanteiroService;
import br.com.nord_tool_backend.storage.ArmazenamentoService;
import br.com.nord_tool_backend.storage.ArquivoDownload;
import br.com.nord_tool_backend.storage.ArquivoValidador;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

/**
 * Mapeamento de pendências do canteiro (subaba B): cada pendência nasce com foto e local, e a cada revisão
 * recebe um registro "Corrigido" ou "Não corrigido" (com foto opcional). Tudo da obra escolhida no perfil.
 */
@Service
@RequiredArgsConstructor
public class PendenciaCanteiroServiceImpl implements PendenciaCanteiroService {

    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    static final Set<String> REVISOES = Set.of("CORRIGIDA", "NAO_CORRIGIDA");
    static final int MAX_LOCAL = 120;
    static final int MAX_TEXTO = 1000;

    private final PendenciaCanteiroRepository repository;
    private final AutorizacaoService autorizacao;
    private final ContextoFaseService contexto;
    private final ArmazenamentoService armazenamento;
    private final Clock relogio = Clock.system(FUSO);

    private LocalDate hoje() {
        return LocalDate.now(relogio);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PendenciaCanteiroDto> listar(boolean todas) {
        autorizacao.exigir(Modulo.MAPEAMENTOS, Acao.LEITURA);
        return repository.listar(contexto.obraEscolhida(), null, todas, hoje());
    }

    @Override
    @Transactional
    public PendenciaCanteiroDto criar(String local, String descricao, String nomeFoto, byte[] foto) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.MAPEAMENTOS, Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        String l = texto(local, MAX_LOCAL, "Informe o local da pendência");
        String d = texto(descricao, MAX_TEXTO, "Descreva a pendência");
        if (foto == null || foto.length == 0) throw new EntradaInvalidaException("Tire ou escolha a foto da pendência");
        Long arquivo = salvarFoto(nomeFoto, foto);
        Long id = repository.inserir(obra, l, d, hoje(), u.getId());
        repository.inserirRegistro(id, "ABERTA", arquivo, null, hoje(), u.getId());
        return buscar(id, obra);
    }

    @Override
    @Transactional
    public PendenciaCanteiroDto revisar(Long id, String situacao, String observacao, String nomeFoto, byte[] foto) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.MAPEAMENTOS, Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        String s = situacao == null ? "" : situacao.trim().toUpperCase();
        if (!REVISOES.contains(s)) throw new EntradaInvalidaException("Situação inválida: use CORRIGIDA ou NAO_CORRIGIDA");
        PendenciaCanteiroDto atual = buscar(id, obra);
        if (atual.getDtCorrigida() != null) throw new EntradaInvalidaException("Esta pendência já foi corrigida");
        String obs = observacao == null || observacao.isBlank() ? null : texto(observacao, MAX_TEXTO, "");
        if ("CORRIGIDA".equals(s) && (foto == null || foto.length == 0))
            throw new EntradaInvalidaException("Tire a foto de como ficou depois de corrigido");
        Long arquivo = foto == null || foto.length == 0 ? null : salvarFoto(nomeFoto, foto);
        repository.inserirRegistro(id, s, arquivo, obs, hoje(), u.getId());
        if ("CORRIGIDA".equals(s)) repository.marcarCorrigida(id, obra, hoje());
        return buscar(id, obra);
    }

    @Override
    @Transactional
    public void excluir(Long id) {
        autorizacao.exigir(Modulo.MAPEAMENTOS, Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        List<Long> arquivos = repository.arquivos(id, obra);
        if (repository.excluir(id, obra) == 0) throw new NaoEncontradoException("Pendência não encontrada");
        arquivos.forEach(armazenamento::apagar);
    }

    @Override
    @Transactional(readOnly = true)
    public ArquivoDownload foto(Long idRegistro) {
        autorizacao.exigir(Modulo.MAPEAMENTOS, Acao.LEITURA);
        Long arquivo = repository.arquivoDoRegistro(idRegistro, contexto.obraEscolhida())
                .orElseThrow(() -> new NaoEncontradoException("Foto não encontrada"));
        return new ArquivoDownload(armazenamento.abrir(arquivo), arquivo);
    }

    private PendenciaCanteiroDto buscar(Long id, Long obra) {
        return repository.listar(obra, id, true, hoje()).stream().findFirst()
                .orElseThrow(() -> new NaoEncontradoException("Pendência não encontrada"));
    }

    private Long salvarFoto(String nome, byte[] bytes) {
        String n = nome == null || nome.isBlank() ? "foto.jpg" : nome;
        return armazenamento.salvar(n, ArquivoValidador.validarImagem(n, bytes), bytes);
    }

    private static String texto(String valor, int max, String obrigatorio) {
        String v = valor == null ? "" : valor.trim();
        if (v.isEmpty()) throw new EntradaInvalidaException(obrigatorio);
        if (v.length() > max) throw new EntradaInvalidaException("Texto muito longo (máximo de " + max + " caracteres)");
        return v;
    }
}
