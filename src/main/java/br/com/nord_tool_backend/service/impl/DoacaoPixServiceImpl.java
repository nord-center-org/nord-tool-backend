package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.dto.DoacaoPixDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.form.DoacaoPixForm;
import br.com.nord_tool_backend.repository.ConfiguracaoSistemaRepository;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.DoacaoPixService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * FUNC-22: Pix de contribuição. O administrador cadastra a chave (e-mail, CPF, CNPJ, telefone com +55 ou chave
 * aleatória), o nome e a cidade do recebedor; o aparelho gera o QR Code estático com esses dados.
 */
@Service
@RequiredArgsConstructor
public class DoacaoPixServiceImpl implements DoacaoPixService {

    static final String CHAVE = "DOACAO_PIX";
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern ALEATORIA = Pattern.compile("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$");
    private static final Pattern TELEFONE = Pattern.compile("^\\+55\\d{10,11}$");

    private final ConfiguracaoSistemaRepository repository;
    private final AutorizacaoService autorizacao;
    private final ObjectMapper mapper;

    @Override
    @Transactional(readOnly = true)
    public Optional<DoacaoPixDto> buscar() {
        autorizacao.exigirAutenticado();
        return repository.buscar(CHAVE).flatMap(this::ler);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Optional<DoacaoPixDto> salvar(DoacaoPixForm form) {
        UsuarioAutenticado eu = autorizacao.exigir(Modulo.ADMINISTRACAO, Acao.ADMIN);
        String chave = form == null || form.getChave() == null ? "" : form.getChave().trim();
        if (chave.isEmpty()) {
            repository.remover(CHAVE);
            return Optional.empty();
        }
        DoacaoPixDto pix = new DoacaoPixDto(normalizarChave(chave), texto(form.getNome(), 25, "o nome do recebedor"),
                texto(form.getCidade(), 15, "a cidade do recebedor"));
        try {
            repository.salvar(CHAVE, mapper.writeValueAsString(pix), eu.getId());
        } catch (JsonProcessingException e) {
            throw new EntradaInvalidaException("Pix inválido", e);
        }
        return Optional.of(pix);
    }

    /** E-mail, CPF (11 dígitos), CNPJ (14), telefone (+55 com DDD) ou chave aleatória; pontuação de CPF/CNPJ sai. */
    static String normalizarChave(String chave) {
        if (EMAIL.matcher(chave).matches()) return chave.toLowerCase(Locale.ROOT);
        String minuscula = chave.toLowerCase(Locale.ROOT);
        if (ALEATORIA.matcher(minuscula).matches()) return minuscula;
        String semEspaco = chave.replaceAll("[\\s()-]", "");
        if (TELEFONE.matcher(semEspaco).matches()) return semEspaco;
        String digitos = chave.replaceAll("[.\\-/\\s]", "");
        if (digitos.matches("\\d{11}") || digitos.matches("\\d{14}")) return digitos;
        throw new EntradaInvalidaException("Chave Pix inválida: use e-mail, CPF, CNPJ, telefone com +55 ou a chave aleatória");
    }

    private static String texto(String valor, int max, String nome) {
        String v = valor == null ? "" : valor.trim();
        if (v.isEmpty()) throw new EntradaInvalidaException("Informe " + nome);
        if (v.length() > max) throw new EntradaInvalidaException("Use no máximo " + max + " caracteres para " + nome);
        return v;
    }

    private Optional<DoacaoPixDto> ler(String json) {
        try {
            DoacaoPixDto pix = mapper.readValue(json, DoacaoPixDto.class);
            return pix == null || pix.getChave() == null || pix.getChave().isEmpty() ? Optional.empty() : Optional.of(pix);
        } catch (JsonProcessingException e) {
            return Optional.empty();
        }
    }
}
