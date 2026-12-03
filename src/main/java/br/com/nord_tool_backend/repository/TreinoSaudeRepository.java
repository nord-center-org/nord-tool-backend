package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.DietaPratoDto;
import br.com.nord_tool_backend.dto.MedidaCorporalDto;
import br.com.nord_tool_backend.form.MedidaCorporalForm;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Dieta e medidas corporais (Treinos v2). Todos os métodos filtram pelo dono. */
public interface TreinoSaudeRepository {

    Optional<String> buscarPerfil(Long idDono);

    void salvarPerfil(Long idDono, String json);

    List<DietaPratoDto> listarPratos(Long idDono, LocalDate de, LocalDate ate);

    Optional<DietaPratoDto> buscarPrato(Long idDono, Long id);

    Long inserirPrato(Long idDono, LocalDate data, String nome, String itensJson);

    int excluirPrato(Long idDono, Long id);

    List<DietaPratoDto> listarReceitas(Long idDono, Long id);

    Long inserirReceita(Long idDono, String nome, String itensJson);

    int alterarReceita(Long idDono, Long id, String nome, String itensJson);

    int excluirReceita(Long idDono, Long id);

    List<MedidaCorporalDto> listarMedidas(Long idDono, Long id);

    Long salvarMedida(Long idDono, MedidaCorporalForm form);

    int excluirMedida(Long idDono, Long id);
}
