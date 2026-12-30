package br.com.nord_tool_backend.guard;

import org.junit.jupiter.api.Test;
import org.springframework.asm.ClassReader;
import org.springframework.asm.ClassVisitor;
import org.springframework.asm.Handle;
import org.springframework.asm.MethodVisitor;
import org.springframework.asm.Opcodes;
import org.springframework.asm.Type;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.classreading.MetadataReader;
import org.springframework.core.type.classreading.SimpleMetadataReaderFactory;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * CQRS verificado (SPEC-18 E04). Leitura e escrita ficam separadas nos controllers e nas transações:
 * <ul>
 *   <li>todo {@code @RestController} fica em {@code controller/read} ou {@code controller/write};</li>
 *   <li>{@code controller/read} só tem rotas {@code GET}; {@code controller/write} não tem {@code GET};</li>
 *   <li>nenhuma rota {@code GET} chama um serviço com transação de escrita, e o serviço transacional que ela chama
 *       roda em {@code @Transactional(readOnly = true)}.</li>
 * </ul>
 * A guarda lê o bytecode de cada rota {@code GET}, inclusive métodos privados e lambdas do próprio controller, e
 * confere as anotações da implementação de cada serviço chamado. Ela vê a chamada direta do controller; o que um
 * serviço chama por dentro fica com o banco, que recusa gravar numa transação {@code readOnly}.
 * A guarda também confere o que o serviço faz dentro da própria classe: chamar um método de repository que grava, ou
 * ler o banco sem transação {@code readOnly}, reprova.
 * <p>Limites: é detecção de padrões conhecidos, não análise do SQL. Acesso ao banco é chamada a um tipo de
 * {@code repository/} ou a {@code JdbcTemplate}; gravação é reconhecida pelo nome do método ({@link #GRAVA}), então
 * um {@code INSERT ... RETURNING} dentro de um {@code queryForObject} passa despercebido aqui. Interface sem
 * implementação {@code @Service} encontrada fica de fora. O que escapa daqui esbarra na transação {@code readOnly},
 * que o Postgres recusa para gravação. Exceções fechadas, com o motivo, em {@link #GET_QUE_GRAVA} e
 * {@link #LEITURA_QUE_GRAVA}.
 */
class CqrsGuardTest {

    private static final String RAIZ = "br.com.nord_tool_backend";
    private static final String PACOTE_LEITURA = RAIZ + ".controller.read.";
    private static final String PACOTE_ESCRITA = RAIZ + ".controller.write.";
    private static final String PACOTE_SERVICO = RAIZ.replace('.', '/') + "/service/";

    /**
     * Rotas GET que gravam de propósito. Cada uma com o motivo; uma rota nova aqui precisa de revisão.
     * Chave: "Controller#metodo".
     */
    private static final Map<String, String> GET_QUE_GRAVA = Map.of(
            "CentralEntregasWriteController#callback",
            "retorno do OAuth do GitHub: o provedor só chama por GET e a rota grava o vínculo da conta");

    /**
     * Serviços chamados por GET que gravam hoje, cada um com o que grava. Ficam fora da regra até a etapa que muda o
     * contrato da rota (a gravação passa para um POST ou para o momento em que o dado nasce). Não acrescente novos.
     * Chave: "ServiceImpl#metodo".
     */
    private static final Map<String, String> LEITURA_QUE_GRAVA = Map.ofEntries(
            Map.entry("FinanceiroServiceImpl#listar", "semeia pessoa e categorias da conta Básica na primeira visita"),
            Map.entry("FinanceiroServiceImpl#listarPessoas", "semeia pessoa e categorias da conta Básica na primeira visita"),
            Map.entry("FinanceiroServiceImpl#listarCategorias", "semeia pessoa e categorias da conta Básica na primeira visita"),
            Map.entry("FinanceiroProjecaoServiceImpl#obterConfiguracao", "cria a configuração padrão na primeira visita"),
            Map.entry("FinanceiroProjecaoServiceImpl#obterMes", "cria a configuração padrão na primeira visita, dentro de uma transação readOnly"),
            Map.entry("FinanceiroInvestimentoServiceImpl#listar", "guarda a cotação consultada fora"),
            Map.entry("ExportacaoDadosServiceImpl#escrever", "registra a conclusão da exportação dos dados (SPEC-20 E04)"),
            Map.entry("IntegracaoServiceImpl#relatorioCronograma", "marca o último uso do token da integração"),
            Map.entry("IntegracaoServiceImpl#relatorioCronogramaTexto", "marca o último uso do token da integração"),
            Map.entry("LugiaServiceImpl#mensagens", "marca a conversa como lida ao abrir"),
            Map.entry("MarketingServiceImpl#contaFilaPrivada", "guarda os tokens renovados da rede social"),
            Map.entry("MarketingServiceImpl#painel", "guarda os tokens renovados da rede social"),
            Map.entry("MarketingServiceImpl#publicacoes", "marca como presas as publicações paradas"));

    /** Nome de método de repository que grava. */
    private static final Pattern GRAVA = Pattern.compile(
            "\\.(inserir|alterar|atualizar|excluir|apagar|salvar|registrar|marcar|garantir|criar|gravar|remover|update|insert|delete|batchUpdate|execute)\\w*", Pattern.CASE_INSENSITIVE);

    @Test
    void todoControllerFicaEmReadOuWrite() {
        List<String> fora = new ArrayList<>();
        for (Class<?> c : controllers()) {
            String nome = c.getName();
            if (!nome.startsWith(PACOTE_LEITURA) && !nome.startsWith(PACOTE_ESCRITA)) fora.add(nome);
        }
        assertEquals(List.of(), fora, "controllers fora de controller/read e controller/write");
    }

    @Test
    void controllersDeLeituraSoTemGetEOsDeEscritaNaoTemGet() {
        List<String> erros = new ArrayList<>();
        for (Class<?> c : controllers()) {
            boolean leitura = c.getName().startsWith(PACOTE_LEITURA);
            boolean escrita = c.getName().startsWith(PACOTE_ESCRITA);
            for (Method m : c.getDeclaredMethods()) {
                Set<RequestMethod> verbos = verbos(m);
                if (verbos.isEmpty()) continue;
                String rota = c.getSimpleName() + "#" + m.getName();
                if (leitura && !verbos.equals(Set.of(RequestMethod.GET))) erros.add(rota + " em read com " + verbos);
                if (escrita && verbos.contains(RequestMethod.GET) && !GET_QUE_GRAVA.containsKey(rota)) {
                    erros.add(rota + " é GET dentro de write");
                }
            }
        }
        assertEquals(List.of(), erros);
    }

    @Test
    void rotasGetSoChamamServicosDeLeitura() throws IOException {
        Map<Class<?>, Class<?>> implementacoes = implementacoesDosServicos();
        List<String> erros = new ArrayList<>();
        Set<String> excecoesUsadas = new TreeSet<>();
        int conferidas = 0;
        for (Class<?> c : controllers()) {
            Map<String, Set<Chamada>> chamadasPorMetodo = chamadasPorMetodo(c);
            for (Method m : c.getDeclaredMethods()) {
                if (!verbos(m).contains(RequestMethod.GET)) continue;
                String rota = c.getSimpleName() + "#" + m.getName();
                if (GET_QUE_GRAVA.containsKey(rota)) continue;
                conferidas++;
                for (Chamada chamada : alcancadas(chamadasPorMetodo, Type.getInternalName(c), m.getName() + Type.getMethodDescriptor(m))) {
                    if (!chamada.dono().startsWith(PACOTE_SERVICO)) continue;
                    Class<?> servico = carregar(chamada.dono().replace('/', '.'));
                    Class<?> impl = servico.isInterface() ? implementacoes.get(servico) : servico;
                    if (impl == null) continue;
                    String alvo = impl.getSimpleName() + "#" + chamada.nome();
                    if (LEITURA_QUE_GRAVA.containsKey(alvo)) {
                        excecoesUsadas.add(alvo);
                        continue;
                    }
                    Transactional tx = transacao(impl, chamada);
                    Set<String> banco = acessosAoBanco(impl, chamada);
                    Set<String> gravacoes = new TreeSet<>();
                    for (String acesso : banco) if (GRAVA.matcher(acesso).find()) gravacoes.add(acesso);
                    if (tx != null && !tx.readOnly()) {
                        erros.add(rota + " chama " + alvo + ", que tem transação de escrita");
                    } else if (!gravacoes.isEmpty()) {
                        erros.add(rota + " chama " + alvo + ", que grava: " + gravacoes);
                    } else if (tx == null && !banco.isEmpty()) {
                        erros.add(rota + " chama " + alvo + ", que lê o banco sem @Transactional(readOnly = true)");
                    }
                }
            }
        }
        assertTrue(conferidas > 100, "a guarda deveria conferir mais de cem rotas GET, conferiu " + conferidas);
        assertEquals(List.of(), erros);
        assertEquals(new TreeSet<>(LEITURA_QUE_GRAVA.keySet()), excecoesUsadas, "exceção sem rota GET que a use: tire da lista");
    }

    // ---------------------------------------------------------------- apoio

    private record Chamada(String dono, String nome, String descritor) {}

    /**
     * Todos os {@code @RestController}, inclusive os ligados por {@code @ConditionalOnProperty}: a varredura lê o
     * classpath direto, sem avaliar condições, para um controller desligado por padrão não escapar da guarda.
     */
    private static List<Class<?>> controllers() {
        List<Class<?>> lista = new ArrayList<>();
        try {
            PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
            SimpleMetadataReaderFactory leitor = new SimpleMetadataReaderFactory(resolver);
            for (Resource r : resolver.getResources("classpath*:" + RAIZ.replace('.', '/') + "/controller/**/*.class")) {
                MetadataReader meta = leitor.getMetadataReader(r);
                if (meta.getAnnotationMetadata().hasAnnotation(RestController.class.getName())) {
                    lista.add(carregar(meta.getClassMetadata().getClassName()));
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        assertTrue(lista.size() > 100, "a varredura deveria achar mais de cem controllers, achou " + lista.size());
        return lista;
    }

    private static Set<RequestMethod> verbos(Method m) {
        RequestMapping mapa = AnnotatedElementUtils.findMergedAnnotation(m, RequestMapping.class);
        if (mapa == null) return Set.of();
        RequestMethod[] v = mapa.method().length > 0 ? mapa.method() : RequestMethod.values();
        return new HashSet<>(Arrays.asList(v));
    }

    /** Interface de serviço -> a implementação anotada com @Service. */
    private static Map<Class<?>, Class<?>> implementacoesDosServicos() {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Service.class));
        Map<Class<?>, Class<?>> mapa = new HashMap<>();
        for (BeanDefinition bd : scanner.findCandidateComponents(RAIZ)) {
            Class<?> impl = carregar(bd.getBeanClassName());
            if (Modifier.isAbstract(impl.getModifiers())) continue;
            for (Class<?> i : impl.getInterfaces()) mapa.putIfAbsent(i, impl);
        }
        return mapa;
    }

    /** Anotação @Transactional que vale para o método da implementação (no método ou na classe). */
    private static Transactional transacao(Class<?> impl, Chamada chamada) {
        Type[] args = Type.getArgumentTypes(chamada.descritor());
        for (Method m : impl.getMethods()) {
            if (!m.getName().equals(chamada.nome()) || m.isBridge()) continue;
            Class<?>[] p = m.getParameterTypes();
            if (p.length != args.length) continue;
            boolean igual = true;
            for (int i = 0; i < p.length && igual; i++) igual = Type.getType(p[i]).equals(args[i]);
            if (!igual) continue;
            Transactional noMetodo = AnnotatedElementUtils.findMergedAnnotation(m, Transactional.class);
            return noMetodo != null ? noMetodo : AnnotatedElementUtils.findMergedAnnotation(impl, Transactional.class);
        }
        return AnnotatedElementUtils.findMergedAnnotation(impl, Transactional.class);
    }

    /** Chamadas feitas por cada método do controller (nome+descritor), lendo o bytecode da classe. */
    private static Map<String, Set<Chamada>> chamadasPorMetodo(Class<?> controller) throws IOException {
        String recurso = "/" + controller.getName().replace('.', '/') + ".class";
        Map<String, Set<Chamada>> mapa = new HashMap<>();
        try (InputStream in = controller.getResourceAsStream(recurso)) {
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int acesso, String nome, String descritor, String assinatura, String[] excecoes) {
                    Set<Chamada> chamadas = mapa.computeIfAbsent(nome + descritor, k -> new HashSet<>());
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int op, String dono, String metodo, String desc, boolean interfaceDono) {
                            chamadas.add(new Chamada(dono, metodo, desc));
                        }

                        @Override
                        public void visitInvokeDynamicInsn(String n, String d, Handle bootstrap, Object... argumentos) {
                            for (Object a : argumentos) {
                                if (a instanceof Handle h) chamadas.add(new Chamada(h.getOwner(), h.getName(), h.getDesc()));
                            }
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG);
        }
        return mapa;
    }

    /** Chamadas alcançadas a partir do método, seguindo métodos e lambdas do próprio controller. */
    private static Set<Chamada> alcancadas(Map<String, Set<Chamada>> chamadasPorMetodo, String classe, String inicio) {
        Set<String> vistos = new TreeSet<>();
        Set<Chamada> todas = new HashSet<>();
        Deque<String> fila = new ArrayDeque<>(List.of(inicio));
        while (!fila.isEmpty()) {
            String atual = fila.pop();
            if (!vistos.add(atual)) continue;
            for (Chamada c : chamadasPorMetodo.getOrDefault(atual, Set.of())) {
                todas.add(c);
                if (c.dono().equals(classe) && chamadasPorMetodo.containsKey(c.nome() + c.descritor())) fila.push(c.nome() + c.descritor());
            }
        }
        return todas;
    }

    /** Chamadas a repository ou JdbcTemplate alcançadas pelo método da implementação, dentro da própria classe. */
    private static Set<String> acessosAoBanco(Class<?> impl, Chamada chamada) throws IOException {
        Set<String> banco = new TreeSet<>();
        String classe = Type.getInternalName(impl);
        for (Chamada c : alcancadas(chamadasPorMetodo(impl), classe, chamada.nome() + chamada.descritor())) {
            if (c.dono().contains("/repository/") || c.dono().endsWith("JdbcTemplate")) {
                banco.add(c.dono().substring(c.dono().lastIndexOf('/') + 1) + "." + c.nome());
            }
        }
        return banco;
    }

    private static Class<?> carregar(String nome) {
        try {
            return Class.forName(nome, false, CqrsGuardTest.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }
}
