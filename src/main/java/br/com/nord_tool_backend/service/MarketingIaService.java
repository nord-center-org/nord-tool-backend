package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.form.MarketingIaForm;
import java.time.Instant;
import java.util.List;

/** Estúdio IA do Marketing (v4): gera imagens e vídeos curtos no ComfyUI com os workflows do Open Higgsfield. */
public interface MarketingIaService {
    Estudio estudio();
    Geracao gerar(MarketingIaForm form);
    List<Geracao> geracoes();
    Arquivo arquivo(String id, int indice);

    /** usoComercial: LIVRE, LIMITADO ou NAO_COMERCIAL; uma receita bloqueada aparece, mas não gera. */
    record Receita(String id, String nome, String tipo, String modelo, String usoComercial, String aviso, boolean bloqueada) { }

    record Estudio(boolean habilitado, List<Receita> receitas) { }

    /** estado: NA_FILA, PRONTO ou FALHOU. */
    record Geracao(String id, String receita, String tipo, String prompt, String estado, String aviso, int arquivos,
                   Instant criadoEm) { }

    /** Arquivo gerado, copiado na entrada e na saída para não expor o array. */
    final class Arquivo {
        private final String nome;
        private final String tipo;
        private final byte[] dados;

        public Arquivo(String nome, String tipo, byte[] dados) {
            this.nome = nome;
            this.tipo = tipo;
            this.dados = dados.clone();
        }

        public String nome() { return nome; }
        public String tipo() { return tipo; }
        public byte[] dados() { return dados.clone(); }
    }
}
