package br.com.nord_tool_backend.service.marketing;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Receitas do Estúdio IA (Marketing v4): o workflow do Open Higgsfield que cada uma usa, onde entram o texto, a
 * semente e o tamanho, e a licença dos pesos do modelo. Os nós vêm de {@code video-director/references/routing.md}
 * do open-higgsfield-skills (commit 99697cd).
 */
public enum ReceitaIa {
    IMAGEM_FLUX3_KLEIN("imagem-flux3-klein", "Imagem · FLUX 3 Klein", Tipo.IMAGEM, "flux3_klein_distilled_t2i.api.json",
            List.of("4.text"), List.of("7.seed"), List.of("6.width"), List.of("6.height"),
            UsoComercial.LIMITADO, "FLUX 3 Klein",
            "Uso comercial gratuito só para quem fatura menos de US$ 5 milhões por ano."),
    IMAGEM_FLUX2_4B("imagem-flux2-klein-4b", "Imagem rápida · FLUX.2 Klein 4B", Tipo.IMAGEM, "flux2_klein_t2i_lean.api.json",
            List.of("74.text"), List.of("73.noise_seed"), List.of("62.width", "66.width"), List.of("62.height", "66.height"),
            UsoComercial.LIVRE, "FLUX.2 Klein 4B",
            "Licença Apache-2.0, segundo o Open Higgsfield; ainda não conferida no cartão do modelo."),
    IMAGEM_DESIGN("imagem-design", "Arte com texto · Ming-Image 0.2", Tipo.IMAGEM, "ming_image_02_design_t2i.api.json",
            List.of("80:77.value"), List.of("80:26.noise_seed"), List.of("80:59.value"), List.of("80:60.value"),
            UsoComercial.LIVRE, "Ming-Image 0.2 Design",
            "Licença MIT, segundo o Open Higgsfield; ainda não conferida no cartão do modelo."),
    VIDEO_LTX25("video-ltx25", "Vídeo curto · LTX-2.5", Tipo.VIDEO, "ltx25_t2v.api.json",
            List.of("900.string_a"), List.of("338.noise_seed"), List.of("356.width"), List.of("356.height"),
            UsoComercial.LIMITADO, "LTX-2.5",
            "LTX-2 Community License: uso comercial gratuito só para quem fatura menos de US$ 10 milhões por ano."),
    IMAGEM_FLUX2_9B("imagem-flux2-klein-9b", "Imagem · FLUX.2 Klein 9B", Tipo.IMAGEM, null,
            List.of(), List.of(), List.of(), List.of(),
            UsoComercial.NAO_COMERCIAL, "FLUX.2 Klein 9B",
            "Licença FLUX Non-Commercial: não permite uso comercial, por isso fica bloqueado no Marketing.");

    public enum Tipo { IMAGEM, VIDEO }

    /** LIVRE: sem limite de faturamento; LIMITADO: comercial só abaixo de um faturamento; NAO_COMERCIAL: bloqueado. */
    public enum UsoComercial { LIVRE, LIMITADO, NAO_COMERCIAL }

    private final String id;
    private final String nome;
    private final Tipo tipo;
    private final String workflow;
    private final List<String> prompt;
    private final List<String> semente;
    private final List<String> largura;
    private final List<String> altura;
    private final UsoComercial uso;
    private final String modelo;
    private final String aviso;

    ReceitaIa(String id, String nome, Tipo tipo, String workflow, List<String> prompt, List<String> semente,
              List<String> largura, List<String> altura, UsoComercial uso, String modelo, String aviso) {
        this.id = id;
        this.nome = nome;
        this.tipo = tipo;
        this.workflow = workflow;
        this.prompt = prompt;
        this.semente = semente;
        this.largura = largura;
        this.altura = altura;
        this.uso = uso;
        this.modelo = modelo;
        this.aviso = aviso;
    }

    public static Optional<ReceitaIa> porId(String id) {
        return Arrays.stream(values()).filter(r -> r.id.equals(id)).findFirst();
    }

    /** Largura e altura: vertical 9:16 para Reels, Shorts e TikTok, ou quadrado. O LTX dobra o tamanho no fim. */
    public int[] tamanho(boolean vertical) {
        if (tipo == Tipo.VIDEO) return vertical ? new int[] {384, 672} : new int[] {512, 512};
        return vertical ? new int[] {864, 1536} : new int[] {1024, 1024};
    }

    public boolean bloqueada() {
        return uso == UsoComercial.NAO_COMERCIAL || workflow == null;
    }

    public String getId() { return id; }
    public String getNome() { return nome; }
    public Tipo getTipo() { return tipo; }
    public String getWorkflow() { return workflow; }
    public List<String> getPrompt() { return prompt; }
    public List<String> getSemente() { return semente; }
    public List<String> getLargura() { return largura; }
    public List<String> getAltura() { return altura; }
    public UsoComercial getUso() { return uso; }
    public String getModelo() { return modelo; }
    public String getAviso() { return aviso; }
}
