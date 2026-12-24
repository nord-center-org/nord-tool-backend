package br.com.nord_tool_backend.service.lugia;

import br.com.nord_tool_backend.dto.LugiaMensagemDto;

import java.util.List;
import java.util.function.Consumer;

/** Um provedor de IA da Lugia (Claude, ChatGPT, Gemini, gratuitos). Fica disponível com chave e ao menos um modelo. */
public interface LugiaIaProvider {

    /** Identificador gravado nas mensagens: claude, openai, gemini, groq, openrouter, mistral, nvidia ou ollama. */
    String id();

    /** Nome exibido no seletor. */
    String nome();

    List<String> modelos();

    boolean disponivel();

    /** Tem plano gratuito: entra na cadeia do modo Automático. */
    default boolean gratuito() { return false; }

    /** Lê imagens e PDFs anexados (os outros recebem só um aviso no lugar do anexo). */
    default boolean leAnexos() { return false; }

    /**
     * SPEC-10 E03: o modelo pode receber dado pessoal (anexo, chat dos cadernos). Quem responde {@code false} some da
     * escolha e da cadeia do Automático numa conversa que tem ou já teve dado sensível. Os provedores fixos, já na lista
     * de suboperadores, recebem.
     */
    default boolean aceitaDadosPessoais(String modelo) { return true; }

    /**
     * Gera a resposta para o histórico (a última mensagem é a do usuário), transmitindo o texto em pedaços.
     * Lança {@link LugiaFalhaException} com mensagem para a pessoa.
     */
    LugiaResposta conversar(String modelo, String sistema, List<LugiaMensagemDto> historico, Consumer<String> aoTexto);
}
