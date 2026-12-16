package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.FvDto;
import br.com.nord_tool_backend.form.FvConfigForm;
import br.com.nord_tool_backend.form.FvIniciosForm;
import br.com.nord_tool_backend.form.FvRegistroForm;
import br.com.nord_tool_backend.form.FvStatusLoteForm;

import java.util.List;

public interface FvService {
    List<FvDto.ConfigCiclo> config();

    FvDto.ConfigCiclo configurar(String ciclo, FvConfigForm form);

    FvDto.Inicios registrarInicios(FvIniciosForm form);

    List<FvDto.Inicio> inicios();

    List<FvDto.Registro> registros();

    FvDto.Registro cadastrar(FvRegistroForm form);

    FvDto.Registro alterar(Long id, FvRegistroForm form);

    void excluir(Long id);

    /** Linha do tempo da FV (quem criou, colou o link, mudou o status, abriu reinspeção). */
    List<FvDto.Evento> historico(Long id);

    /** Cria a reinspeção pendente de uma FV reprovada, no mesmo pavimento e ciclo, ligada à original. */
    FvDto.Registro abrirReinspecao(Long id);

    /** Mesmo status para várias FVs, com as regras de {@link #alterar}; devolve quais passaram e quais ficaram de fora. */
    FvDto.StatusEmLote alterarStatus(FvStatusLoteForm form);
}
