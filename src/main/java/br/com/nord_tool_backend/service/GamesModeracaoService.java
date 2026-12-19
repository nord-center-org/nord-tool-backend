package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.GamesBanimentoDto;
import br.com.nord_tool_backend.dto.GamesDenunciaDto;
import br.com.nord_tool_backend.dto.GamesRecursoDto;
import br.com.nord_tool_backend.form.GamesDecisaoRecursoForm;
import br.com.nord_tool_backend.form.GamesDenunciaForm;
import br.com.nord_tool_backend.form.GamesRevisaoForm;
import java.util.List;

/** SPEC-37 E04: denúncia nas salas de jogo e de voz, revisão humana, banimento temporário e recurso. */
public interface GamesModeracaoService {
    void denunciar(GamesDenunciaForm form);
    /** Banimento que vale agora para quem pergunta, ou null. */
    GamesBanimentoDto meuBanimento();
    void recorrer(Long banimento, String texto);
    List<GamesDenunciaDto> fila();
    void revisar(Long denuncia, GamesRevisaoForm form);
    void revogar(Long banimento);
    List<GamesRecursoDto> recursos();
    void decidirRecurso(Long recurso, GamesDecisaoRecursoForm form);
}
