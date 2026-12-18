package br.com.nord_tool_backend.dto;

/** SPEC-20 E04: exportação conferida (login, módulo e limite) e pronta para ser escrita na resposta. */
public record ExportacaoPreparadaDto(Long idUsuario, String modulo, String nomeArquivo) {
    public boolean completa() {
        return modulo == null;
    }
}
