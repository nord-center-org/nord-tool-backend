package br.com.nord_tool_backend.service.compartilhamento;

import br.com.nord_tool_backend.security.Modulo;

/**
 * O que pode ser compartilhado e o módulo exigido para ver. A fase 1 entrega o caderno; planilhas, documentos, mapas
 * e designs usam a mesma tabela nas próximas fases (features/compartilhamento/v1.md).
 */
public enum RecursoCompartilhado {
    CADERNO(Modulo.BLOCO_NOTAS);

    private final Modulo modulo;

    RecursoCompartilhado(Modulo modulo) {
        this.modulo = modulo;
    }

    public Modulo modulo() {
        return modulo;
    }

    /** Código da URL ("caderno" ou "CADERNO"); desconhecido é nulo. */
    public static RecursoCompartilhado de(String codigo) {
        if (codigo == null) return null;
        String c = codigo.trim().toUpperCase();
        for (RecursoCompartilhado r : values()) if (r.name().equals(c)) return r;
        return null;
    }
}
