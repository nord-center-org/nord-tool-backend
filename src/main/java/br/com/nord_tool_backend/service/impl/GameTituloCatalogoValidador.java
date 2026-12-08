package br.com.nord_tool_backend.service.impl;

import java.text.Normalizer;
import java.util.regex.Pattern;

/** Valida títulos de exibição. Títulos nunca são caminhos no volume de jogos. */
final class GameTituloCatalogoValidador {
    private static final Pattern INVALIDO = Pattern.compile("[\\p{Cc}\\p{Cf}/\\\\<>]");
    private GameTituloCatalogoValidador() { }

    static String validar(String entrada, String extensoes) {
        String nome = entrada == null ? "" : Normalizer.normalize(entrada, Normalizer.Form.NFC);
        if (INVALIDO.matcher(nome).find()) throw invalido();
        nome = nome.strip().replaceFirst("(?iu)\\.(?:" + extensoes + ")$", "").strip();
        if (nome.length() > 156 || nome.isBlank() || !nome.codePoints().anyMatch(Character::isLetterOrDigit)) {
            throw invalido();
        }
        return nome;
    }

    private static IllegalArgumentException invalido() {
        return new IllegalArgumentException("Informe um título de 1 a 156 caracteres, sem separadores de caminho.");
    }
}
