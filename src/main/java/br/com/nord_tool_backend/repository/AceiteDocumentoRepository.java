package br.com.nord_tool_backend.repository;

import java.util.Map;

/** SPEC-20 E02: versões vigentes dos textos legais e os aceites de cada usuário. */
public interface AceiteDocumentoRepository {
    /** Documento → maior versão já publicada. */
    Map<String, Integer> versoesVigentes();
    /** Documento → maior versão que o usuário aceitou. */
    Map<String, Integer> versoesAceitas(Long idUsuario);
    /** Grava o aceite; repetir o mesmo aceite não faz nada. */
    void registrar(Long idUsuario, String documento, int versao);
}
