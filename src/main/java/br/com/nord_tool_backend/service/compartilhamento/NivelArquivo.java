package br.com.nord_tool_backend.service.compartilhamento;

/** Nível de quem acessa um arquivo: o dono faz tudo; EDITAR muda o conteúdo; VER só abre, exporta e copia. */
public enum NivelArquivo {
    VER(1),
    EDITAR(2),
    DONO(3);

    private final int peso;

    NivelArquivo(int peso) {
        this.peso = peso;
    }

    public boolean atende(NivelArquivo exigido) {
        return peso >= exigido.peso;
    }

    /** VER ou EDITAR (o que pode ser compartilhado); outro valor é nulo. */
    public static NivelArquivo compartilhavel(String codigo) {
        if (codigo == null) return null;
        String c = codigo.trim().toUpperCase();
        if (VER.name().equals(c)) return VER;
        if (EDITAR.name().equals(c)) return EDITAR;
        return null;
    }
}
