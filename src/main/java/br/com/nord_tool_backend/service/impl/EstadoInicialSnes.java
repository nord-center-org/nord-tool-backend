package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.regex.Pattern;

/** Checkpoint temporário da sala. Nunca inclui a ROM e não é publicado no catálogo. */
final class EstadoInicialSnes {
    static final int MAX_BYTES = 1024 * 1024;
    private static final int VERSAO_LAKE = 2;
    private static final Pattern HASH = Pattern.compile("[a-f0-9]{64}");
    private final byte[] bytes;
    final String rom;
    final String motor;
    final String digest;

    EstadoInicialSnes(String rom, String motor, byte[] bytes) {
        if (rom == null || motor == null || !HASH.matcher(rom).matches() || !HASH.matcher(motor).matches()
                || bytes == null || bytes.length < 0x20000 || bytes.length > MAX_BYTES
                || bytes[0] != 'L' || bytes[1] != 'S' || bytes[2] != 'S' || bytes[3] != 'F') {
            throw new EntradaInvalidaException("Save de SNES inválido.");
        }
        ByteBuffer cabecalho = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        if (cabecalho.getInt(4) != VERSAO_LAKE || cabecalho.getInt(8) != bytes.length) {
            throw new EntradaInvalidaException("Save incompleto ou incompatível com o núcleo SNES.");
        }
        this.rom = rom;
        this.motor = motor;
        this.bytes = bytes.clone();
        this.digest = calcularDigest(this.bytes);
    }

    String base64() { return Base64.getEncoder().encodeToString(bytes); }

    private static String calcularDigest(byte[] dados) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(dados);
            StringBuilder hex = new StringBuilder(64);
            for (byte b : h) hex.append(Character.forDigit((b & 0xff) >>> 4, 16)).append(Character.forDigit(b & 0xf, 16));
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível.", e);
        }
    }
}
