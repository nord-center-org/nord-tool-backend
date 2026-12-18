package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.DocumentoVersaoDto;
import br.com.nord_tool_backend.dto.MensagemDto;
import br.com.nord_tool_backend.form.AceiteDocumentoForm;

import java.util.List;

/** SPEC-20 E02: versões vigentes dos textos legais, aceite no cadastro, aceite de versão nova e pendências. */
public interface AceiteDocumentoService {
    /** Versões vigentes de todos os textos (rota pública). */
    List<DocumentoVersaoDto> vigentes();

    /**
     * Confere as versões que a pessoa leu no cadastro, antes de criar a conta. Sem nenhuma versão (tela antiga), não
     * confere nada e o aceite fica pendente. Com alguma, exige as duas e recusa com {@code VERSAO_DESATUALIZADA} se
     * alguma não for a vigente.
     */
    void conferirCadastro(Integer versaoPrivacidade, Integer versaoTermosUso);

    /** Grava o aceite do cadastro, na mesma transação da conta. Sem versões, não grava nada. */
    void registrarCadastro(Long idUsuario, Integer versaoPrivacidade, Integer versaoTermosUso);

    /** Aceite de uma versão pelo usuário logado. */
    MensagemDto aceitar(AceiteDocumentoForm form);

    /** Textos exigidos de todo usuário cuja versão vigente ele ainda não aceitou. */
    List<String> pendentes(Long idUsuario);
}
