package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.SacChamadoDto;
import br.com.nord_tool_backend.dto.SacNovidadesDto;
import br.com.nord_tool_backend.form.SacRespostaForm;
import br.com.nord_tool_backend.storage.ArquivoDownload;

import java.util.List;

public interface SacService {
    /** Imagem anexada ao chamado: nome do arquivo e bytes. */
    final class Anexo {
        public final String nome;
        public final byte[] bytes;

        public Anexo(String nome, byte[] bytes) {
            this.nome = nome;
            this.bytes = bytes;
        }
    }

    /**
     * Os chamados da pessoa; com {@code todos} (só ADMIN do SAC), os de todo mundo. v6: a esteira (aberto e em
     * andamento) vem inteira; dos concluídos, só a primeira página (os mais novos).
     */
    List<SacChamadoDto> listar(boolean todos);

    /** v6: a próxima página de concluídos (resolvido e recusado), com id menor que {@code antesDe}. */
    List<SacChamadoDto> concluidos(boolean todos, Long antesDe);

    /** Abre o chamado; v6: {@code cdTipo} ERRO, MELHORIA ou DUVIDA (vazio = MELHORIA). */
    SacChamadoDto abrir(String nmTitulo, String txDescricao, String txTela, String cdTipo, List<Anexo> anexos);

    SacChamadoDto responder(Long id, SacRespostaForm form);

    /** v6: mensagem nova na conversa, de quem abriu ou de um ADMIN do SAC. */
    SacChamadoDto enviarMensagem(Long id, String txMensagem);

    /** v6: quem abriu diz que o chamado resolvido não resolveu; ele volta para a esteira. */
    SacChamadoDto reabrir(Long id, String txMotivo);

    void excluir(Long id);

    ArquivoDownload baixarImagem(Long idImagem);

    /** Novidades da pessoa (resposta ou status novo não vistos) e, para o ADMIN do SAC, quantos chamados estão abertos. */
    SacNovidadesDto novidades();

    /** Quem abriu viu estes chamados: some o aviso. */
    void marcarVistos(List<Long> ids);
}
