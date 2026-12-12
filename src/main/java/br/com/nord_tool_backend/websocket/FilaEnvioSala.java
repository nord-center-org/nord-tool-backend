package br.com.nord_tool_backend.websocket;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Ordena mensagens por conexão, sem esperar que a rede do destinatário aceite os bytes. */
final class FilaEnvioSala {

    @FunctionalInterface
    interface Transporte {
        void enviar(String mensagem, Consumer<Boolean> concluir);
    }

    private static final String CONEXAO_LENTA = "Conexão da sala muito lenta";
    private final int limiteBytes;
    private final int limiteMensagens;
    private final Transporte transporte;
    private final Consumer<String> fechar;
    private static final class Mensagem {
        private final String texto;
        private final int bytes;

        private Mensagem(String texto, int bytes) {
            this.texto = texto;
            this.bytes = bytes;
        }
    }

    private final Deque<Mensagem> pendentes = new ArrayDeque<>();
    private final AtomicInteger trabalho = new AtomicInteger();
    private int bytes;
    private int mensagens;
    private boolean emEnvio;
    private boolean encerrada;
    private String motivo;

    FilaEnvioSala(int limiteBytes, int limiteMensagens, Transporte transporte, Consumer<String> fechar) {
        this.limiteBytes = limiteBytes;
        this.limiteMensagens = limiteMensagens;
        this.transporte = transporte;
        this.fechar = fechar;
    }

    void adicionar(String mensagem) {
        int tamanho = mensagem.getBytes(StandardCharsets.UTF_8).length;
        synchronized (this) {
            if (encerrada || motivo != null) return;
            if (mensagens >= limiteMensagens || tamanho > limiteBytes - bytes) {
                falhar();
            } else {
                pendentes.addLast(new Mensagem(mensagem, tamanho));
                bytes += tamanho;
                mensagens++;
            }
        }
        drenar();
    }

    void fecharDepoisDosEnvios(String razao) {
        synchronized (this) {
            if (encerrada || motivo != null) return;
            motivo = razao;
        }
        drenar();
    }

    synchronized void descartar() {
        encerrada = true;
        pendentes.clear();
        bytes = mensagens = 0;
    }

    private void falhar() {
        pendentes.clear();
        bytes = mensagens = 0;
        emEnvio = false;
        motivo = CONEXAO_LENTA;
    }

    private void drenar() {
        if (trabalho.getAndIncrement() != 0) return;
        int sinais = 1;
        do {
            enviarProximo();
            sinais = trabalho.addAndGet(-sinais);
        } while (sinais != 0);
    }

    private void enviarProximo() {
        Mensagem mensagem;
        String motivoFinal = null;
        synchronized (this) {
            if (encerrada || emEnvio) return;
            mensagem = pendentes.pollFirst();
            if (mensagem != null) {
                emEnvio = true;
            } else if (motivo != null) {
                encerrada = true;
                motivoFinal = motivo;
            }
        }
        if (mensagem != null) {
            try {
                transporte.enviar(mensagem.texto, ok -> concluir(mensagem, ok));
            } catch (IllegalStateException e) {
                concluir(mensagem, false);
            }
        } else if (motivoFinal != null) {
            fechar.accept(motivoFinal);
        }
    }

    private void concluir(Mensagem mensagem, boolean ok) {
        synchronized (this) {
            if (encerrada || !emEnvio) return;
            if (ok) {
                emEnvio = false;
                bytes -= mensagem.bytes;
                mensagens--;
            } else {
                falhar();
            }
        }
        drenar();
    }
}