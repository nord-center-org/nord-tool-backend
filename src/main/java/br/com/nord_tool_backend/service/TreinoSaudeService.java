package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.DietaPratoDto;
import br.com.nord_tool_backend.dto.MedidaCorporalDto;
import br.com.nord_tool_backend.form.DietaPerfilForm;
import br.com.nord_tool_backend.form.DietaPratoForm;
import br.com.nord_tool_backend.form.MedidaCorporalForm;

import java.time.LocalDate;
import java.util.List;

/** Treinos v2: dieta (perfil da calculadora, pratos do dia, receitas) e medidas corporais do usuário logado. */
public interface TreinoSaudeService {

    /** null quando a pessoa ainda não preencheu a calculadora. */
    DietaPerfilForm perfil();

    DietaPerfilForm salvarPerfil(DietaPerfilForm form);

    List<DietaPratoDto> pratos(LocalDate de, LocalDate ate);

    DietaPratoDto criarPrato(DietaPratoForm form);

    void excluirPrato(Long id);

    List<DietaPratoDto> receitas();

    DietaPratoDto criarReceita(DietaPratoForm form);

    DietaPratoDto alterarReceita(Long id, DietaPratoForm form);

    void excluirReceita(Long id);

    List<MedidaCorporalDto> medidas();

    MedidaCorporalDto salvarMedida(MedidaCorporalForm form);

    void excluirMedida(Long id);
}
