package br.com.nord_tool_backend.service.impl;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Properties;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Persistencia do piloto em volume dedicado. Uma unica instancia escreve neste volume. */
public final class CatalogoIsoDisco {
    public static final int BLOCO = 4 * 1024 * 1024;
    public static final long MAX_ISO = 9L * 1024 * 1024 * 1024;
    private static final String META = "iso.properties";
    private final Path raiz;
    private final long cota;
    private final int vagas;

    public CatalogoIsoDisco(Path raiz, long cota, int vagas) throws IOException {
        if (!raiz.isAbsolute() || cota < 65536 || vagas < 1) throw new IllegalArgumentException("Volume de ISO invalido.");
        this.raiz = Files.createDirectories(raiz).toRealPath();
        this.cota = cota;
        this.vagas = vagas;
    }

    public synchronized Map<String, Object> iniciar(long usuario, String nome, long bytes) throws IOException {
        if (usuario <= 0 || nome == null || nome.length() > 160 || !nome.matches("(?iu)[\\p{L}\\p{M}\\p{N} _.,()\\[\\]'!-]+\\.iso")
                || bytes < 65536 || bytes > MAX_ISO || bytes % 2048 != 0) throw new IllegalArgumentException("Nome ou tamanho da ISO invalido.");
        List<Path> existentes = diretorios();
        long reservado = 0;
        long faltam = 0;
        for (Path dir : existentes) {
            Properties p = ler(dir);
            long total = quantidade(p);
            reservado += total;
            if (publico(p)) continue;
            if (p.getProperty("dono").equals(Long.toString(usuario))) {
                if (p.getProperty("nome").equals(nome) && total == bytes) return manifesto(dir, p);
                throw new IllegalArgumentException("Conclua ou cancele o envio anterior antes de iniciar outro.");
            }
            for (int i = 0; i < blocos(quantidade(p)); i++) {
                if (p.containsKey("bloco." + i)) total -= Math.min(BLOCO, quantidade(p) - (long) i * BLOCO);
            }
            faltam += total;
        }
        if (existentes.size() >= vagas || bytes > cota - reservado || bytes > Files.getFileStore(raiz).getUsableSpace() - faltam) {
            throw new IllegalArgumentException("O catalogo nao tem espaco para esta ISO.");
        }
        Path dir = Files.createDirectory(raiz.resolve(UUID.randomUUID().toString()));
        Properties p = new Properties();
        p.setProperty("dono", Long.toString(usuario));
        p.setProperty("nome", nome);
        p.setProperty("bytes", Long.toString(bytes));
        p.setProperty("criadoEm", java.time.Instant.now().toString());
        gravar(dir, p);
        return manifesto(dir, p);
    }

    public synchronized Map<String, Object> envio(long usuario, UUID id) throws IOException {
        Path dir = existe(id);
        Properties p = ler(dir);
        exigirDono(usuario, p);
        return manifesto(dir, p);
    }

    public synchronized void bloco(long usuario, UUID id, int indice, String hash, InputStream corpo) throws IOException {
        Path dir = existe(id);
        Properties p = ler(dir);
        exigirDono(usuario, p);
        if (publico(p) || hash == null || !hash.matches("[a-f0-9]{64}")) throw new IllegalArgumentException("Bloco invalido.");
        int esperado = tamanho(p, indice);
        byte[] dados = corpo.readNBytes(esperado + 1);
        if (dados.length != esperado || !hash.equals(sha(dados))) throw new IllegalArgumentException("Bloco corrompido.");
        if (indice == 0) validarCabecalho(dados);
        String chave = "bloco." + indice;
        String anterior = p.getProperty(chave);
        if (anterior != null && !anterior.equals(hash)) throw new IllegalArgumentException("Escolha a mesma ISO para retomar o envio.");
        if (anterior == null) {
            gravaAtomico(dir.resolve("p-" + indice), dados);
            p.setProperty(chave, hash);
            gravar(dir, p);
        }
    }

    public synchronized Map<String, Object> publicar(long usuario, UUID id) throws IOException {
        Path dir = existe(id);
        Properties p = ler(dir);
        exigirDono(usuario, p);
        if (!publico(p)) {
            for (int i = 0; i < blocos(quantidade(p)); i++) {
                if (!p.containsKey("bloco." + i) || !Files.isRegularFile(dir.resolve("p-" + i))
                        || Files.size(dir.resolve("p-" + i)) != tamanho(p, i)) throw new IllegalArgumentException("O envio ainda nao terminou.");
            }
            p.setProperty("publicado", "true");
            gravar(dir, p);
        }
        return manifesto(dir, p);
    }

    public synchronized List<Map<String, Object>> listar() throws IOException {
        List<Map<String, Object>> lista = new ArrayList<>();
        for (Path dir : diretorios()) {
            Properties p = ler(dir);
            if (publico(p)) lista.add(resumo(dir, p));
        }
        return lista;
    }

    public synchronized Map<String, Object> renomear(UUID id, String nome) throws IOException {
        String titulo = GameTituloCatalogoValidador.validar(nome, "iso");
        Path dir = existe(id);
        Properties p = ler(dir);
        if (!publico(p)) throw novoAusente();
        p.setProperty("titulo", titulo);
        gravar(dir, p);
        return manifesto(dir, p);
    }

    public synchronized Map<String, Object> publicado(UUID id) throws IOException {
        Path dir = existe(id);
        Properties p = ler(dir);
        if (!publico(p)) throw novoAusente();
        return manifesto(dir, p);
    }

    public synchronized byte[] baixar(UUID id, int indice) throws IOException {
        Path dir = existe(id);
        Properties p = ler(dir);
        if (!publico(p)) throw novoAusente();
        int esperado = tamanho(p, indice);
        try (InputStream stream = Files.newInputStream(dir.resolve("p-" + indice))) {
            byte[] bytes = stream.readNBytes(esperado + 1);
            if (bytes.length != esperado || !sha(bytes).equals(p.getProperty("bloco." + indice))) throw new IOException("Bloco indisponivel.");
            return bytes;
        }
    }

    public synchronized void cancelar(long usuario, UUID id) throws IOException {
        Path dir = existe(id);
        Properties p = ler(dir);
        exigirDono(usuario, p);
        if (publico(p)) throw new IllegalArgumentException("Nao e possivel cancelar uma ISO ja publicada.");
        try (Stream<Path> filhos = Files.list(dir)) {
            for (Path filho : filhos.collect(Collectors.toList())) {
                if (!filho.getFileName().toString().equals(META)) Files.delete(filho);
            }
        }
        Files.delete(dir.resolve(META));
        Files.delete(dir);
    }

    private List<Path> diretorios() throws IOException {
        try (Stream<Path> dirs = Files.list(raiz)) {
            return dirs.filter(Files::isDirectory).filter(p -> Files.isRegularFile(p.resolve(META)))
                    .filter(p -> p.getFileName().toString().matches("[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}"))
                    .collect(Collectors.toList());
        }
    }

    private Path existe(UUID id) {
        Path p = raiz.resolve(id.toString());
        if (!Files.isRegularFile(p.resolve(META))) throw novoAusente();
        return p;
    }

    private static NoSuchElementException novoAusente() {
        return new NoSuchElementException("ISO nao encontrada.");
    }

    private static void exigirDono(long dono, Properties p) {
        if (!Long.toString(dono).equals(p.getProperty("dono"))) throw novoAusente();
    }

    private static boolean publico(Properties p) { return "true".equals(p.getProperty("publicado")); }
    private static long quantidade(Properties p) { return Long.parseLong(p.getProperty("bytes")); }
    private static int blocos(long bytes) { return (int) ((bytes + BLOCO - 1) / BLOCO); }

    private static int tamanho(Properties p, int i) {
        long n = quantidade(p);
        if (i < 0 || i >= blocos(n)) throw new IllegalArgumentException("Indice de bloco invalido.");
        return (int) Math.min(BLOCO, n - (long) i * BLOCO);
    }

    private static Map<String, Object> resumo(Path dir, Properties p) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", dir.getFileName().toString());
        String titulo = p.getProperty("titulo");
        dto.put("nome", titulo == null ? p.getProperty("nome") : titulo + ".iso");
        dto.put("bytes", quantidade(p));
        dto.put("criadoEm", p.getProperty("criadoEm"));
        return dto;
    }

    private static Map<String, Object> manifesto(Path dir, Properties p) {
        Map<String, Object> dto = resumo(dir, p);
        List<String> hashes = new ArrayList<>();
        for (int i = 0; i < blocos(quantidade(p)); i++) hashes.add(p.getProperty("bloco." + i));
        dto.put("hashes", hashes);
        dto.put("publicado", publico(p));
        return dto;
    }

    private static Properties ler(Path dir) throws IOException {
        Properties p = new Properties();
        try (InputStream stream = Files.newInputStream(dir.resolve(META))) { p.load(stream); }
        return p;
    }

    private static void gravar(Path dir, Properties p) throws IOException {
        Path temporario = Files.createTempFile(dir, "meta-", ".tmp");
        try {
            try (OutputStream stream = Files.newOutputStream(temporario)) { p.store(stream, null); }
            Files.move(temporario, dir.resolve(META), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temporario); }
    }

    private static void gravaAtomico(Path caminho, byte[] dados) throws IOException {
        Path temporario = Files.createTempFile(caminho.getParent(), "bloco-", ".tmp");
        try {
            Files.write(temporario, dados);
            Files.move(temporario, caminho, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temporario); }
    }

    private static String sha(byte[] dados) {
        try {
            StringBuilder s = new StringBuilder(64);
            for (byte b : MessageDigest.getInstance("SHA-256").digest(dados)) {
                s.append(Character.forDigit((b & 255) >>> 4, 16)).append(Character.forDigit(b & 15, 16));
            }
            return s.toString();
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    private static void validarCabecalho(byte[] dados) {
        for (int i = 32768; i + 6 < Math.min(65536, dados.length); i += 2048) {
            if (dados[i + 1] == 67 && dados[i + 2] == 68 && dados[i + 3] == 48
                    && dados[i + 4] == 48 && dados[i + 5] == 49 && dados[i + 6] == 1) {
                if (dados[i] == 1) return;
                if ((dados[i] & 255) == 255) break;
            }
        }
        throw new IllegalArgumentException("A imagem nao possui um descritor ISO9660 valido.");
    }
}
