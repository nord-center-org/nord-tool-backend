package br.com.nord_tool_backend.service.impl;

import org.springframework.transaction.annotation.Transactional;
import br.com.nord_tool_backend.dto.ExportacaoPreparadaDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.LimiteRequisicoesException;
import br.com.nord_tool_backend.repository.ExportacaoDadosRepository;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.ExportacaoDadosService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.ObjectMapper;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * SPEC-20 E04. O ZIP é escrito direto na resposta, um JSON por item de cada módulo, sem montar o arquivo na memória
 * nem no disco: o tamanho dos dados não impede a exportação. As queries ficam em {@code query/exportacao.properties}
 * ({@code EXP.<MODULO>.<ITEM>}) e todas filtram pelo usuário logado.
 */
@Service
@RequiredArgsConstructor
public class ExportacaoDadosServiceImpl implements ExportacaoDadosService {

    static final int HORAS_LIMITE = 24;
    static final String CD_LIMITE = "EXPORTACAO_LIMITE";
    static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm");
    /** Módulo → itens, na ordem em que entram no ZIP. Cada item tem a query EXP.<MODULO>.<ITEM>. */
    static final Map<String, List<String>> MODULOS = catalogo();

    /** Módulo → itens com arquivos (EXA.* lista, EXC.* ou EXC.ARQUIVO entrega o conteúdo), em <modulo>/arquivos/<item>/. */
    static final Map<String, List<String>> ARQUIVOS = Map.of(
            "CASAMENTO", List.of("ANEXOS_FORNECEDORES", "ARTES"),
            "CAIXINHA", List.of("COMPROVANTES"),
            "ATENDIMENTO", List.of("IMAGENS"),
            "ESTUDOS", List.of("IMAGENS", "PDFS", "FUNDOS_PAGINA"),
            "MUSICA", List.of("ARQUIVOS", "GRAVACOES"),
            "MARKETING", List.of("CAPTURAS", "VIDEOS"));
    /** Itens cujo conteúdo não está em arquivo_armazenado e têm a própria query EXC.<MODULO>.<ITEM>. */
    static final List<String> CONTEUDO_PROPRIO = List.of("MUSICA.GRAVACOES");
    static final int MAX_NOME = 80;

    private final ExportacaoDadosRepository repository;
    private final AutorizacaoService autorizacao;
    private final ObjectMapper mapper;
    private final Clock clock;

    private static Map<String, List<String>> catalogo() {
        Map<String, List<String>> m = new LinkedHashMap<>();
        m.put("CONTA", List.of("USUARIO", "ACEITES", "AVATAR", "MENU_FAVORITO", "NOTIFICACAO_PREFERENCIA"));
        m.put("FINANCEIRO", List.of("PESSOAS", "LANCAMENTOS", "LEITURAS_FATURA", "INVESTIMENTOS", "OPERACOES", "PROVENTOS"));
        m.put("CAIXINHA", List.of("RESPONSAVEIS", "LANCAMENTOS"));
        m.put("CASAMENTO", List.of("CONVIDADOS", "FORNECEDORES", "MARCOS", "CONFIGURACAO", "ARTES"));
        m.put("TREINO", List.of("TREINOS", "EXERCICIOS", "SESSOES", "SESSOES_EXERCICIOS", "MEDIDAS", "DIETA_PERFIL",
                "DIETA_PRATOS", "DIETA_RECEITAS"));
        m.put("ESTUDOS", List.of("CURSOS", "MATERIAS", "AVALIACOES", "CADERNOS", "PAGINAS", "ARQUIVOS_TEXTO", "MAPAS_MENTAIS"));
        m.put("ATENDIMENTO", List.of("CHAMADOS", "MENSAGENS"));
        m.put("LUGIA", List.of("CONVERSAS", "MENSAGENS"));
        m.put("MUSICA", List.of("MUSICAS", "PROJETOS", "CIFRAS_ENVIADAS", "CIFRAS_RECEBIDAS", "GRAVACOES"));
        m.put("ACESSOS", List.of("ATIVIDADE", "MUDANCAS_PERMISSAO", "APARELHOS", "INTEGRACOES", "CADASTRO_LEGADO"));
        m.put("NOTIFICACOES", List.of("CAIXA", "ENVIADAS", "APARELHOS_PUSH"));
        m.put("COMPARTILHAMENTOS", List.of("FEITOS", "RECEBIDOS", "CRONOGRAMAS_RECEBIDOS", "RELATORIOS_RECEBIDOS"));
        m.put("OBRAS", List.of("AGENDA", "CUBICAGENS", "DIARIOS_CRIADOS", "RELATORIOS_CRIADOS", "MAPEAMENTOS_CRIADOS",
                "PENDENCIAS_CRIADAS"));
        m.put("MARKETING", List.of("CONTAS", "PUBLICACOES", "CAPTURAS", "PROJETOS_VIDEO", "RENDERIZACOES"));
        m.put("EQUIPE", List.of("INTEGRANTE", "EVENTOS"));
        m.put("GAMES", List.of("PARTIDAS", "CONQUISTAS", "COPAS", "CARREIRA", "FAVORITOS", "PONTOS_DAVI_JOB"));
        return m;
    }

    @Override
    public List<String> modulos() {
        return MODULOS.keySet().stream().map(m -> m.toLowerCase(Locale.ROOT)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ExportacaoPreparadaDto preparar(String modulo) {
        Long idUsuario = autorizacao.exigirAutenticado().getId();
        String hoje = LocalDateTime.now(clock).toLocalDate().toString();
        if (modulo == null || modulo.isBlank()) {
            repository.ultimaConclusao(idUsuario)
                    .map(ultima -> ultima.plusHours(HORAS_LIMITE))
                    .filter(liberada -> liberada.isAfter(LocalDateTime.now(clock)))
                    .ifPresent(liberada -> {
                        throw new LimiteRequisicoesException(CD_LIMITE, "Você já exportou todos os seus dados nas últimas "
                                + HORAS_LIMITE + " horas. A próxima exportação completa fica liberada em "
                                + liberada.format(DATA_HORA) + ". Enquanto isso, baixe um módulo por vez.");
                    });
            return new ExportacaoPreparadaDto(idUsuario, null, "nordtool-meus-dados-" + hoje + ".zip");
        }
        String m = modulo.trim().toUpperCase(Locale.ROOT);
        if (!MODULOS.containsKey(m)) throw new EntradaInvalidaException("Módulo inválido");
        return new ExportacaoPreparadaDto(idUsuario, m, "nordtool-meus-dados-" + m.toLowerCase(Locale.ROOT) + "-" + hoje + ".zip");
    }

    @Override
    public void escrever(ExportacaoPreparadaDto exportacao, OutputStream saida) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(saida, StandardCharsets.UTF_8);
        zip.putNextEntry(new ZipEntry("leia-me.txt"));
        zip.write(leiaMe(exportacao).getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
        for (Map.Entry<String, List<String>> modulo : MODULOS.entrySet()) {
            if (!exportacao.completa() && !modulo.getKey().equals(exportacao.modulo())) continue;
            for (String item : modulo.getValue()) {
                zip.putNextEntry(new ZipEntry(modulo.getKey().toLowerCase(Locale.ROOT) + "/" + item.toLowerCase(Locale.ROOT) + ".json"));
                escreverItem("EXP." + modulo.getKey() + "." + item, exportacao.idUsuario(), zip);
                zip.closeEntry();
            }
            escreverArquivos(modulo.getKey(), exportacao.idUsuario(), zip);
        }
        zip.finish();
        zip.flush();
        // Só depois do último byte: um download que caiu no meio não conta para o limite.
        if (exportacao.completa()) repository.registrarConclusao(exportacao.idUsuario(), LocalDateTime.now(clock));
    }

    private void escreverArquivos(String modulo, Long idUsuario, ZipOutputStream zip) throws IOException {
        for (String item : ARQUIVOS.getOrDefault(modulo, List.of())) {
            String chave = modulo + "." + item;
            String conteudo = CONTEUDO_PROPRIO.contains(chave) ? "EXC." + chave : "EXC.ARQUIVO";
            String pasta = modulo.toLowerCase(Locale.ROOT) + "/arquivos/" + item.toLowerCase(Locale.ROOT) + "/";
            for (ExportacaoDadosRepository.Arquivo arquivo : repository.listarArquivos("EXA." + chave, idUsuario)) {
                zip.putNextEntry(new ZipEntry(pasta + nomeSeguro(arquivo)));
                repository.copiarConteudo(conteudo, idUsuario, arquivo.id(), zip);
                zip.closeEntry();
            }
        }
    }

    /** O id na frente evita nomes repetidos; o resto vira só letras, números, ponto, hífen e sublinhado. */
    static String nomeSeguro(ExportacaoDadosRepository.Arquivo arquivo) {
        String nome = arquivo.nome() == null ? "arquivo" : arquivo.nome().replaceAll("[^A-Za-z0-9._-]", "_").replaceAll("^\\.+", "");
        if (nome.isEmpty()) nome = "arquivo";
        if (nome.length() > MAX_NOME) nome = nome.substring(nome.length() - MAX_NOME);
        return arquivo.id().replaceAll("[^A-Za-z0-9_-]", "_") + "-" + nome;
    }

    private void escreverItem(String chave, Long idUsuario, OutputStream zip) {
        try (JsonGenerator json = mapper.createGenerator(naoFechar(zip))) {
            json.writeStartArray();
            repository.percorrer(chave, idUsuario, json::writePOJO);
            json.writeEndArray();
        }
    }

    private String leiaMe(ExportacaoPreparadaDto exportacao) {
        return "Exportação dos seus dados no NordTool, gerada em " + LocalDateTime.now(clock).format(DATA_HORA) + ".\n"
                + (exportacao.completa() ? "Contém todos os módulos." : "Contém só o módulo " + exportacao.modulo().toLowerCase(Locale.ROOT) + ".")
                + "\nCada pasta é um módulo e cada arquivo .json é uma lista com os seus registros. Os arquivos que você enviou"
                + " (fotos, anexos, comprovantes e gravações) ficam em <módulo>/arquivos/.\n"
                + "Senhas, códigos de acesso e chaves de integração não são exportados.\n";
    }

    /** O gerador JSON fecha a saída ao terminar; aqui fechar só esvazia o buffer e o ZIP continua aberto. */
    private static OutputStream naoFechar(OutputStream saida) {
        return new FilterOutputStream(saida) {
            @Override
            public void write(byte[] b, int off, int len) throws IOException {
                out.write(b, off, len);
            }

            @Override
            public void close() throws IOException {
                flush();
            }
        };
    }
}
