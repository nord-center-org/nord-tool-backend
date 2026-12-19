package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.GameCartuchoDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.repository.GameBibliotecaRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.GameBibliotecaService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GameBibliotecaServiceImpl implements GameBibliotecaService {
    private static final long COTA_CATALOGO = 64L * 1024 * 1024;
    private static final String NAO_ENCONTRADO = "Jogo não encontrado no catálogo.";
    private final GameBibliotecaRepository repository;
    private final AutorizacaoService autorizacao;

    @Override
    @Transactional(readOnly = true)
    public List<GameCartuchoDto> listar() {
        autorizacao.exigir(Modulo.GAMES_EMULACAO, Acao.LEITURA);
        return repository.listar();
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] abrir(UUID id) {
        autorizacao.exigir(Modulo.GAMES_EMULACAO, Acao.LEITURA);
        return repository.abrir(id).orElseThrow(() -> new NaoEncontradoException(NAO_ENCONTRADO));
    }

    @Override
    @Transactional
    public GameCartuchoDto salvar(String arquivo, byte[] bytes, boolean distribuicaoConfirmada) {
        Long dono = autorizacao.exigir(Modulo.GAMES, Acao.ADMIN).getId();
        if (!distribuicaoConfirmada) {
            throw new EntradaInvalidaException("Confirme a autorização para disponibilizar o jogo a todos os usuários.");
        }
        String nome = validar(arquivo, bytes);
        String hash = hash(bytes);
        repository.serializarEscritas();
        Optional<GameCartuchoDto> duplicado = repository.buscarPorHash(hash);
        if (duplicado.isPresent()) {
            return duplicado.get();
        }
        long[] catalogo = repository.usoCatalogo();
        if (catalogo[0] >= 20 || catalogo[1] + bytes.length > COTA_CATALOGO) {
            throw new EntradaInvalidaException("O catálogo chegou ao limite de 20 jogos ou 64 MiB.");
        }
        return repository.inserir(dono, nome, bytes, hash);
    }

    @Override
    @Transactional
    public void remover(UUID id) {
        autorizacao.exigir(Modulo.GAMES, Acao.ADMIN);
        if (!repository.remover(id)) {
            throw new NaoEncontradoException(NAO_ENCONTRADO);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] capa(UUID id) {
        autorizacao.exigir(Modulo.GAMES_EMULACAO, Acao.LEITURA);
        return repository.capa(id).orElseThrow(() -> new NaoEncontradoException("Capa não encontrada."));
    }

    @Override
    @Transactional
    public GameCartuchoDto trocarCapa(UUID id, byte[] bytes) {
        autorizacao.exigir(Modulo.GAMES, Acao.ADMIN);
        byte[] capa = normalizarCapa(bytes);
        return repository.trocarCapa(id, capa).orElseThrow(() -> new NaoEncontradoException(NAO_ENCONTRADO));
    }

    @Override
    @Transactional
    public GameCartuchoDto renomear(UUID id, String nome) {
        autorizacao.exigir(Modulo.GAMES, Acao.ADMIN);
        final String titulo;
        try {
            titulo = GameTituloCatalogoValidador.validar(nome, "sfc|smc");
        } catch (IllegalArgumentException e) {
            throw new EntradaInvalidaException(e.getMessage());
        }
        return repository.renomear(id, titulo).orElseThrow(() -> new NaoEncontradoException(NAO_ENCONTRADO));
    }

    private static byte[] normalizarCapa(byte[] bytes) {
        if (bytes == null || bytes.length < 3 || bytes.length > TAMANHO_MAXIMO_CAPA
                || bytes[0] != (byte) 0xff || bytes[1] != (byte) 0xd8 || bytes[2] != (byte) 0xff) {
            throw new EntradaInvalidaException("A capa deve ser JPG, de até 256 KiB.");
        }
        ImageReader leitor = ImageIO.getImageReadersByFormatName("JPEG").next();
        try (MemoryCacheImageInputStream entrada = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes));
             ByteArrayOutputStream saida = new ByteArrayOutputStream()) {
            leitor.setInput(entrada, true, true);
            int largura = leitor.getWidth(0), altura = leitor.getHeight(0);
            if (largura < 1 || altura < 1 || largura > 512 || altura > 512) {
                throw new EntradaInvalidaException("A capa deve ter até 512 × 512 pixels.");
            }
            BufferedImage imagem = leitor.read(0);
            if (!ImageIO.write(imagem, "JPEG", saida) || saida.size() > TAMANHO_MAXIMO_CAPA) {
                throw new EntradaInvalidaException("Não foi possível preparar a capa.");
            }
            return saida.toByteArray();
        } catch (IOException | IllegalArgumentException e) {
            throw new EntradaInvalidaException("A capa não é um JPG válido.", e);
        } finally {
            leitor.dispose();
        }
    }

    static String validar(String arquivo, byte[] bytes) {
        String nome = (arquivo == null ? "" : arquivo).strip();
        String extensao = nome.toLowerCase(Locale.ROOT);
        if (nome.length() > 160 || nome.length() < 5 || nome.matches("(?s).*[\\p{Cntrl}/\\\\].*")
                || (!extensao.endsWith(".sfc") && !extensao.endsWith(".smc")))
            throw new EntradaInvalidaException("Escolha um arquivo .sfc ou .smc.");
        if (bytes == null || bytes.length < 32768 || bytes.length > TAMANHO_MAXIMO)
            throw new EntradaInvalidaException("Cartucho vazio ou maior que 8 MiB.");
        int desloc = bytes.length % 32768;
        if (desloc != 0 && desloc != 512)
            throw new EntradaInvalidaException("Tamanho inválido para cartucho de Super Nintendo.");
        boolean lo = cabecalho(bytes, 0x7fc0 + desloc, 0x20);
        boolean hi = cabecalho(bytes, 0xffc0 + desloc, 0x21);
        if (lo == hi) throw new EntradaInvalidaException("Cartucho LoROM ou HiROM compatível não identificado.");
        return nome;
    }
    private static boolean cabecalho(byte[] d, int i, int tipo) {
        if (i + 0x3d >= d.length) return false;
        int modo = d[i + 0x15] & 255;
        int reset = (d[i + 0x3c] & 255) | ((d[i + 0x3d] & 255) << 8);
        int expansao = d[i + 0x16] & 255, tamanho = d[i + 0x17] & 255, ram = d[i + 0x18] & 255;
        return (modo == tipo || modo == tipo + 16) && reset >= 0x8000 && expansao <= 2
                && tamanho >= 5 && tamanho <= 13 && ram <= 8;
    }
    private static String hash(byte[] bytes) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder x = new StringBuilder(64);
            for (byte b : d) x.append(Character.forDigit((b >>> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
            return x.toString();
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
