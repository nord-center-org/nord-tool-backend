package br.com.nord_tool_backend.security;

import java.util.Optional;
import java.util.stream.Stream;

/**
 * Módulos sob controle de acesso. O nome da constante é o {@code cd_modulo} gravado em
 * {@code perfil_permissao}/{@code usuario_permissao}; {@code *} (curinga) vale para todos.
 * <p>
 * Subacessos (ex.: {@link #CRONOGRAMA_EXCLUIR}) ficam dentro de um módulo: sem linha própria herdam o módulo;
 * com linha {@code NENHUM} ficam bloqueados; e nunca valem se o módulo não chega no nível mínimo do subacesso.
 */
public enum Modulo {
    VISTORIA,
    TERMO_REPROVA,
    CRONOGRAMA,
    /** Cronograma: excluir demandas. */
    CRONOGRAMA_EXCLUIR(CRONOGRAMA, Acao.ESCRITA),
    /** Cronograma: compartilhar demandas com outras pessoas. */
    CRONOGRAMA_COMPARTILHAR(CRONOGRAMA, Acao.ESCRITA),
    /** Cronograma: criar e alterar atividades fixas (rotina da semana) e desmarcar dias delas. */
    CRONOGRAMA_ROTINA(CRONOGRAMA, Acao.ESCRITA),
    /** Cronograma: criar links do relatório para IA (Gemini etc.). */
    CRONOGRAMA_RELATORIO_IA(CRONOGRAMA, Acao.LEITURA),
    CONTROLE_CHAVES,
    CAIXINHA,
    FINANCEIRO,
    CASAMENTO,
    CADASTROS,
    MEDICOES,
    RELATORIO_FOTOGRAFICO,
    MAPEAMENTOS,
    /** Escadinha 3D: torres da obra, apartamentos, lados A/B e ciclos de cada pavimento. */
    ESCADINHA,
    /** Lugia (chat multi-IA): LEITURA conversa, ESCRITA deixa a IA agir no NordTool, ADMIN libera mudanças de código. */
    LUGIA,
    /** SAC: qualquer pessoa logada abre chamados; ADMIN vê todos, responde e muda o status. */
    SAC,
    /** Placas de obra: LEITURA vê e baixa, ESCRITA cria e altera placas, ADMIN mantém os modelos. */
    PLACAS,
    /** Bloco de notas: cadernos, planilhas, documentos, conversor e o chat dos cadernos (LEITURA vê, ESCRITA cria e altera). */
    BLOCO_NOTAS,
    /** Cubicagem (Mapeamentos): LEITURA vê, ESCRITA cria e altera. */
    CUBICAGEM,
    /** Treinos (Gestão individual): LEITURA vê, ESCRITA registra. */
    TREINOS,
    /** Acadêmico (Gestão individual): cursos, matérias, cadernos da matéria e provas/entregas no cronograma. */
    ACADEMICO,
    /** Repertório: LEITURA vê e toca, ESCRITA cria, altera e compartilha. */
    REPERTORIO,
    /** Mapas mentais (Ferramentas): mapas pessoais; LEITURA vê, ESCRITA cria e altera. */
    MAPAS_MENTAIS,
    /** Fluxo de atividades (Organizacional): mapas da equipe; LEITURA vê, ESCRITA altera, ADMIN exclui os de outras pessoas. */
    FLUXO_ATIVIDADES,
    /** Telas ainda em construção (RTE, Diário de obras, FVs, Projetos...): qualquer nível mostra no menu. */
    TELAS_EM_CONSTRUCAO,
    /** App Android: manter conectado (a sessão não cai); sem este acesso o app pede a senha como o navegador. */
    SESSAO_CONTINUA,
    /** Games (Individual): a Central de jogos e as partidas. */
    GAMES,
    /**
     * Games: emulação (catálogo compartilhado de cartuchos e salas de SNES). Sem linha própria herda GAMES; a liberação
     * por pessoa vem com a SPEC-37 E05, gravando {@code NENHUM} para quem não foi liberado.
     */
    GAMES_EMULACAO(GAMES, Acao.LEITURA),
    /** Marketing: contas de redes sociais conectadas, publicar vídeos e ver as views (cada pessoa só as próprias contas). */
    MARKETING,
    /** Controle de treinamentos (TRC): LEITURA vê o checklist e o painel; ESCRITA cria modelos e importa planilhas. */
    TREINAMENTOS,
    PROJETOS,
    /** Controle de FVs por ciclo da Escadinha: LEITURA vê; ESCRITA configura os ciclos e cadastra as FVs. */
    FVS,
    /** Diário de obra: LEITURA vê os dias e baixa PDF/vídeo; ESCRITA registra fotos e fecha o dia; ADMIN reabre e apaga dias de outros. */
    DIARIO_OBRA,
    /** Central da Equipe: LEITURA vê o escritório simulado e as fichas. */
    CENTRAL_EQUIPE,
    ADMINISTRACAO;

    public static final String CURINGA = "*";

    private final Modulo pai;
    private final Acao minimoDoPai;

    Modulo() {
        this(null, Acao.NENHUM);
    }

    Modulo(Modulo pai, Acao minimoDoPai) {
        this.pai = pai;
        this.minimoDoPai = minimoDoPai;
    }

    /** Módulo de que este subacesso faz parte (vazio para módulos de topo). */
    public Optional<Modulo> pai() {
        return Optional.ofNullable(pai);
    }

    /** Nível que o módulo pai precisa ter para o subacesso valer. */
    public Acao minimoDoPai() {
        return minimoDoPai;
    }

    public boolean subacesso() {
        return pai != null;
    }

    public static Optional<Modulo> de(String codigo) {
        if (codigo == null) return Optional.empty();
        String chave = codigo.trim();
        return Stream.of(values()).filter(m -> m.name().equalsIgnoreCase(chave)).findFirst();
    }
}
