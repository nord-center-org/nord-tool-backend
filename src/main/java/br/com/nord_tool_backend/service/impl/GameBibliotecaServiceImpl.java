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
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GameBibliotecaServiceImpl implements GameBibliotecaService {
    private static final long COTA_CONTA = 64L * 1024 * 1024;
    private static final long COTA_AMBIENTE = 256L * 1024 * 1024;
    private static final String NAO_ENCONTRADO = "Jogo não encontrado na sua conta.";
    private final GameBibliotecaRepository repository;
    private final AutorizacaoService autorizacao;

    @Override
    @Transactional(readOnly = true)
    public List<GameCartuchoDto> listar() {
        Long dono = autorizacao.exigir(Modulo.GAMES, Acao.LEITURA).getId();
        return repository.listar(dono);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] abrir(UUID id) {
        Long dono = autorizacao.exigir(Modulo.GAMES, Acao.LEITURA).getId();
        return repository.abrir(dono, id).orElseThrow(() -> new NaoEncontradoException(NAO_ENCONTRADO));
    }

    @Override
    @Transactional
    public GameCartuchoDto salvar(String arquivo, byte[] bytes) {
        Long dono = autorizacao.exigir(Modulo.GAMES, Acao.ESCRITA).getId();
        String nome = validar(arquivo, bytes);
        String hash = hash(bytes);
        repository.serializarEscritas();
        Optional<GameCartuchoDto> duplicado = repository.buscarPorHash(dono, hash);
        if (duplicado.isPresent()) {
            return duplicado.get();
        }
        long[] conta = repository.usoConta(dono);
        if (conta[0] >= 20 || conta[1] + bytes.length > COTA_CONTA) {
            throw new EntradaInvalidaException("Sua biblioteca na conta chegou ao limite de 20 jogos ou 64 MiB.");
        }
        if (repository.usoAmbiente() + bytes.length > COTA_AMBIENTE) {
            throw new EntradaInvalidaException("A biblioteca na conta está sem espaço. A cópia do aparelho não mudou.");
        }
        return repository.inserir(dono, nome, bytes, hash);
    }

    @Override
    @Transactional
    public void remover(UUID id) {
        Long dono = autorizacao.exigir(Modulo.GAMES, Acao.ESCRITA).getId();
        if (!repository.remover(dono, id)) {
            throw new NaoEncontradoException(NAO_ENCONTRADO);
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
