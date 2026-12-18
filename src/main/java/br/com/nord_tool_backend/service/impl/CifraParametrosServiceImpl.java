package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.service.CifraParametrosService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-256-GCM. A chave é derivada (HMAC-SHA256, com rótulo próprio) das chaves JWT do ambiente, como no cofre do
 * Marketing: não há segredo novo para configurar. Trocar as chaves JWT só faz falhar os e-mails ainda na fila, que
 * duram minutos.
 */
@Service
public class CifraParametrosServiceImpl implements CifraParametrosService {

    private static final int IV = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom ALEATORIO = new SecureRandom();
    private final byte[] chave;

    @Autowired
    public CifraParametrosServiceImpl(@Value("${nord-tool.security.jwt-keys:}") String jwtKeys,
                                      @Value("${nord-tool.security.jwt-secret:}") String jwtSecret) {
        this(base(jwtKeys, jwtSecret));
    }

    CifraParametrosServiceImpl(byte[] base) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(base, "HmacSHA256"));
            this.chave = mac.doFinal("nordtool-email-fila-cifra".getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Sem HMAC-SHA256 na JVM", e);
        }
    }

    private static byte[] base(String jwtKeys, String jwtSecret) {
        String jwt = (jwtKeys == null ? "" : jwtKeys) + "|" + (jwtSecret == null ? "" : jwtSecret);
        if (jwt.length() > 1) return jwt.getBytes(StandardCharsets.UTF_8);
        // Sem nenhuma chave (só no perfil local): vale até reiniciar o servidor.
        byte[] b = new byte[32];
        ALEATORIO.nextBytes(b);
        return b;
    }

    @Override
    public String cifrar(String texto) {
        if (texto == null) return null;
        try {
            byte[] iv = new byte[IV];
            ALEATORIO.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(chave, "AES"), new GCMParameterSpec(TAG_BITS, iv));
            byte[] cifrado = c.doFinal(texto.getBytes(StandardCharsets.UTF_8));
            byte[] tudo = new byte[IV + cifrado.length];
            System.arraycopy(iv, 0, tudo, 0, IV);
            System.arraycopy(cifrado, 0, tudo, IV, cifrado.length);
            return Base64.getEncoder().encodeToString(tudo);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Falha ao cifrar", e);
        }
    }

    @Override
    public String decifrar(String cifrado) {
        if (cifrado == null) return null;
        try {
            byte[] tudo = Base64.getDecoder().decode(cifrado);
            if (tudo.length <= IV) return null;
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(chave, "AES"), new GCMParameterSpec(TAG_BITS, tudo, 0, IV));
            return new String(c.doFinal(tudo, IV, tudo.length - IV), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return null;
        }
    }
}
