package br.com.nord_tool_backend.service.compartilhamento;

/** Com quem: uma pessoa, os membros de uma equipe da obra ou todos com fase na obra. */
public enum AlcanceCompartilhamento {
    USUARIO, EQUIPE, OBRA;

    public static AlcanceCompartilhamento de(String codigo) {
        if (codigo == null) return null;
        String c = codigo.trim().toUpperCase();
        for (AlcanceCompartilhamento a : values()) if (a.name().equals(c)) return a;
        return null;
    }
}
