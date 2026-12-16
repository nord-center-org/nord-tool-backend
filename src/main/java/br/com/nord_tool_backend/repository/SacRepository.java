package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.SacChamadoDto;
import br.com.nord_tool_backend.dto.SacImagemDto;
import br.com.nord_tool_backend.dto.SacMensagemDto;

import java.util.List;
import java.util.Optional;

public interface SacRepository {
    /** A esteira inteira (aberto e em andamento) de todos (idUsuario null) ou de uma pessoa, do mais novo para o mais antigo. */
    List<SacChamadoDto> listar(Long idUsuario);

    /** v6: até {@code limite} concluídos (resolvido e recusado), do mais novo para o mais antigo, com id menor que {@code antesDe}. */
    List<SacChamadoDto> concluidos(Long idUsuario, Long antesDe, int limite);

    Optional<SacChamadoDto> buscar(Long id);

    /** Imagens dos chamados listados (por chamado, na ordem). */
    List<SacImagemDto> imagens(List<Long> idsChamados);

    Optional<SacImagemDto> imagem(Long idImagem);

    Long inserir(Long idUsuario, String nmTitulo, String txDescricao, String txTela, String cdTipo);

    void inserirImagem(Long idChamado, Long idArquivo, int nrOrdem);

    int responder(Long id, String cdStatus, String txResposta, Long idUsuarioResposta);

    /** Ids dos arquivos do chamado (para apagar depois de excluir). */
    List<Long> arquivos(Long idChamado);

    int excluir(Long id);

    /** Chamados da pessoa com novidade não vista (com o avatar de quem respondeu). */
    List<SacChamadoDto> novidades(Long idUsuario);

    /** Marca como vistos os chamados da pessoa. */
    int marcarVistos(Long idUsuario, List<Long> ids);

    /** v6: conversa dos chamados (por chamado, da mais antiga para a mais nova). */
    List<SacMensagemDto> mensagens(List<Long> idsChamados);

    void inserirMensagem(Long idChamado, Long idUsuario, String txMensagem);

    /** v6: volta o chamado resolvido para aberto; 0 se ele não estava resolvido. */
    int reabrir(Long id);

    /** Quantos chamados de todo mundo ainda estão abertos (para o selo dos administradores). */
    int abertos();
}
