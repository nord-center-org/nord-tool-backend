package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.LugiaAssistenteDto;
import br.com.nord_tool_backend.dto.LugiaConversaDto;
import br.com.nord_tool_backend.dto.LugiaMensagemDto;
import br.com.nord_tool_backend.dto.LugiaModelosDto;
import br.com.nord_tool_backend.dto.LugiaPessoaDto;
import br.com.nord_tool_backend.form.LugiaAssistenteForm;
import br.com.nord_tool_backend.form.LugiaChatForm;
import br.com.nord_tool_backend.form.LugiaTituloForm;
import br.com.nord_tool_backend.service.lugia.LugiaSaida;

import java.util.List;

/** Lugia: chat com Claude, ChatGPT e Gemini e, para ADMIN do módulo, o agente que executa pedidos no NordTool. */
public interface LugiaService {

    LugiaModelosDto modelos();

    List<LugiaConversaDto> conversas();

    /** v5: pessoas com quem dá para conversar dentro do chat (sem IA). */
    List<LugiaPessoaDto> pessoas();

    /** v7: assistentes humanos (ex.: Rodolfo) com quem dá para abrir conversa no chat. */
    List<LugiaAssistenteDto> assistentes();

    /** v7: liga a ficha do assistente ao login que responde por ele (só ADMIN da Lugia). */
    LugiaAssistenteDto ligarAssistente(String codigo, LugiaAssistenteForm form);

    /** Mensagens para a tela (anexos sem o conteúdo). */
    List<LugiaMensagemDto> mensagens(Long idConversa);

    void renomear(Long idConversa, LugiaTituloForm form);

    void excluir(Long idConversa);

    /** Valida, grava a mensagem e transmite a resposta em {@code saida} (abre a transmissão só depois de validar). */
    void conversar(LugiaChatForm form, LugiaSaida saida);

    /**
     * Uma pergunta só, pelas IAs gratuitas do modo Automático (passa para a próxima quando uma atinge o limite), sem
     * gravar conversa. Não confere permissão: quem chama já conferiu a do próprio módulo.
     */
    String responderUmaVez(String sistema, String texto);
}
