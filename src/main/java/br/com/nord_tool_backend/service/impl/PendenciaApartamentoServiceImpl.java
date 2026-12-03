package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.PendenciaApartamentoDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.repository.EscadinhaRepository;
import br.com.nord_tool_backend.repository.PendenciaApartamentoRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.ContextoFaseService;
import br.com.nord_tool_backend.service.PendenciaApartamentoService;
import br.com.nord_tool_backend.storage.ArmazenamentoService;
import br.com.nord_tool_backend.storage.ArquivoDownload;
import br.com.nord_tool_backend.storage.ArquivoValidador;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Mapeamento de pendências, subaba Apartamentos: marca uma atividade da Escadinha num apartamento.
 * CONCLUIDA vira "Executado" (E, com a data de hoje) na célula da Escadinha; PENDENCIA vira "Em execução" (X).
 * O atraso continua calculado pela Escadinha (prazo vencido sem conclusão). Uma só fonte de atividades para as duas telas.
 */
@Service
@RequiredArgsConstructor
public class PendenciaApartamentoServiceImpl implements PendenciaApartamentoService {

    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    static final Pattern CHAVE = Pattern.compile("^[A-Za-z0-9_.-]{1,64}\\|[AB]\\|[A-Za-z0-9_.-]{1,64}$");
    static final int MAX_TEXTO = 1000;

    private final PendenciaApartamentoRepository repository;
    private final EscadinhaRepository escadinha;
    private final AutorizacaoService autorizacao;
    private final ContextoFaseService contexto;
    private final ArmazenamentoService armazenamento;
    private final ObjectMapper json;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<PendenciaApartamentoDto.Resumo> resumo() {
        autorizacao.exigir(Modulo.MAPEAMENTOS, Acao.LEITURA);
        return repository.resumo(contexto.obraEscolhida());
    }

    @Override
    @Transactional(readOnly = true)
    public List<PendenciaApartamentoDto> registros(Long idApartamento) {
        autorizacao.exigir(Modulo.MAPEAMENTOS, Acao.LEITURA);
        Long obra = contexto.obraEscolhida();
        apartamento(idApartamento, obra);
        return repository.registros(obra, idApartamento, null);
    }

    @Override
    @Transactional
    public PendenciaApartamentoDto marcar(Long idApartamento, Long idTorre, String chave, String atividade, String situacao,
                                          String descricao, String nomeFoto, byte[] foto) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.MAPEAMENTOS, Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        apartamento(idApartamento, obra);
        if (idTorre == null || escadinha.buscarTorre(obra, idTorre).isEmpty()) throw new NaoEncontradoException("Torre não encontrada nesta obra");
        if (chave == null || !CHAVE.matcher(chave).matches()) throw new EntradaInvalidaException("Atividade da Escadinha inválida");
        String s = situacao == null ? "" : situacao.trim().toUpperCase(Locale.ROOT);
        if (!"CONCLUIDA".equals(s) && !"PENDENCIA".equals(s)) throw new EntradaInvalidaException("Situação inválida: use CONCLUIDA ou PENDENCIA");
        String nome = atividade == null ? "" : atividade.trim();
        if (nome.isEmpty() || nome.length() > 300) throw new EntradaInvalidaException("Informe a atividade");
        String desc = descricao == null || descricao.isBlank() ? null : descricao.trim();
        if (desc != null && desc.length() > MAX_TEXTO) throw new EntradaInvalidaException("Descrição muito longa (máximo de " + MAX_TEXTO + " caracteres)");
        if ("PENDENCIA".equals(s) && desc == null) throw new EntradaInvalidaException("Descreva a pendência");

        LocalDateTime agora = LocalDateTime.now(clock.withZone(FUSO)).withNano(0);
        ObjectNode celula = json.createObjectNode();
        celula.put("s", "CONCLUIDA".equals(s) ? "E" : "X");
        celula.put("d", agora.toLocalDate().toString());
        celula.put("u", u.getId());
        celula.put("h", agora.toString());
        if (escadinha.gravarCelula(obra, idTorre, chave, celula.toString(), u.getId()) == 0) throw new NaoEncontradoException("Torre não encontrada nesta obra");

        Long arquivo = null;
        if (foto != null && foto.length > 0) {
            String n = nomeFoto == null || nomeFoto.isBlank() ? "foto.jpg" : nomeFoto;
            arquivo = armazenamento.salvar(n, ArquivoValidador.validarImagem(n, foto), foto);
        }
        Long id = repository.inserir(obra, idApartamento, idTorre, chave, nome, s, desc, arquivo, u.getId(), agora);
        return repository.registros(obra, null, id).stream().findFirst().orElseThrow(() -> new NaoEncontradoException("Marcação não encontrada"));
    }

    @Override
    @Transactional(readOnly = true)
    public ArquivoDownload foto(Long idRegistro) {
        autorizacao.exigir(Modulo.MAPEAMENTOS, Acao.LEITURA);
        Long arquivo = repository.arquivo(idRegistro, contexto.obraEscolhida()).orElseThrow(() -> new NaoEncontradoException("Foto não encontrada"));
        return new ArquivoDownload(armazenamento.abrir(arquivo), arquivo);
    }

    private void apartamento(Long idApartamento, Long obra) {
        if (idApartamento == null || !repository.apartamentoDaObra(idApartamento, obra)) throw new NaoEncontradoException("Apartamento não encontrado nesta obra");
    }
}
