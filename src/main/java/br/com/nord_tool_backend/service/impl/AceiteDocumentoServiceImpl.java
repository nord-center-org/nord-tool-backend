package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.DocumentoVersaoDto;
import br.com.nord_tool_backend.dto.MensagemDto;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.FalhaInternaException;
import br.com.nord_tool_backend.form.AceiteDocumentoForm;
import br.com.nord_tool_backend.repository.AceiteDocumentoRepository;
import br.com.nord_tool_backend.service.AceiteDocumentoService;
import br.com.nord_tool_backend.service.AutorizacaoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * SPEC-20 E02. A versão vigente vem do banco ({@code documento_versao}); publicar uma nova não exige deploy.
 * O aceite guarda só usuário, documento, versão e data e hora (decisão P3).
 */
@Service
@RequiredArgsConstructor
public class AceiteDocumentoServiceImpl implements AceiteDocumentoService {

    static final String PRIVACIDADE = "PRIVACIDADE";
    static final String TERMOS_USO = "TERMOS_USO";
    /** Exigidos de todo usuário. Os termos da assinatura são aceitos por quem contrata, fora do cadastro. */
    static final List<String> EXIGIDOS = List.of(PRIVACIDADE, TERMOS_USO);
    static final String CD_DESATUALIZADA = "VERSAO_DESATUALIZADA";
    static final String MSG_ACEITE = "Aceite registrado.";

    private final AceiteDocumentoRepository repository;
    private final AutorizacaoService autorizacao;

    @Override
    @Transactional(readOnly = true)
    public List<DocumentoVersaoDto> vigentes() {
        List<DocumentoVersaoDto> lista = new ArrayList<>();
        repository.versoesVigentes().forEach((doc, versao) -> lista.add(new DocumentoVersaoDto(doc, versao)));
        lista.sort((a, b) -> a.getDocumento().compareTo(b.getDocumento()));
        return lista;
    }

    @Override
    public void conferirCadastro(Integer versaoPrivacidade, Integer versaoTermosUso) {
        if (versaoPrivacidade == null && versaoTermosUso == null) return;
        if (versaoPrivacidade == null || versaoTermosUso == null) {
            throw new EntradaInvalidaException("Aceite a Política de Privacidade e os Termos de Uso para criar a conta.");
        }
        Map<String, Integer> vigentes = repository.versoesVigentes();
        conferir(vigentes, PRIVACIDADE, versaoPrivacidade);
        conferir(vigentes, TERMOS_USO, versaoTermosUso);
    }

    @Override
    public void registrarCadastro(Long idUsuario, Integer versaoPrivacidade, Integer versaoTermosUso) {
        if (versaoPrivacidade == null || versaoTermosUso == null) return;
        repository.registrar(idUsuario, PRIVACIDADE, versaoPrivacidade);
        repository.registrar(idUsuario, TERMOS_USO, versaoTermosUso);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MensagemDto aceitar(AceiteDocumentoForm form) {
        Long idUsuario = autorizacao.exigirAutenticado().getId();
        String documento = form.getDocumento().trim().toUpperCase(Locale.ROOT);
        Map<String, Integer> vigentes = repository.versoesVigentes();
        if (!vigentes.containsKey(documento)) throw new EntradaInvalidaException("Documento inválido");
        conferir(vigentes, documento, form.getVersao());
        repository.registrar(idUsuario, documento, form.getVersao());
        return new MensagemDto(MSG_ACEITE);
    }

    @Override
    public List<String> pendentes(Long idUsuario) {
        Map<String, Integer> vigentes = repository.versoesVigentes();
        Map<String, Integer> aceitas = repository.versoesAceitas(idUsuario);
        List<String> lista = new ArrayList<>();
        for (String doc : EXIGIDOS) {
            Integer vigente = vigentes.get(doc);
            if (vigente != null && aceitas.getOrDefault(doc, 0) < vigente) lista.add(doc);
        }
        return lista;
    }

    /** Recusa a versão que não é a vigente, dizendo qual é a nova para a tela abrir e pedir o aceite de novo. */
    private static void conferir(Map<String, Integer> vigentes, String documento, int versaoLida) {
        Integer vigente = vigentes.get(documento);
        if (vigente == null) throw new FalhaInternaException(new IllegalStateException("Sem versão publicada de " + documento));
        if (vigente != versaoLida) {
            throw new ConflitoException(CD_DESATUALIZADA, "O texto " + nome(documento) + " mudou para a versão " + vigente
                    + ". Leia a versão nova e aceite de novo.");
        }
    }

    private static String nome(String documento) {
        return switch (documento) {
            case PRIVACIDADE -> "da Política de Privacidade";
            case TERMOS_USO -> "dos Termos de Uso";
            default -> "dos Termos da Assinatura";
        };
    }
}
