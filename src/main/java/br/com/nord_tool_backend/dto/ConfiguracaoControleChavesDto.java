package br.com.nord_tool_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Regras do Controle de Chaves que valem para todos e o que o usuário logado pode fazer. */
@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ConfiguracaoControleChavesDto {
    /** Cargos que podem liberar chaves; vazio = qualquer cargo com acesso de escrita. */
    private List<Long> idsCargosLiberadores;
    /** O usuário logado pode registrar uma retirada. */
    private Boolean inPodeLiberar;
    /** O usuário logado pode cancelar lançamentos (nível Administrador no módulo). */
    private Boolean inPodeCancelar;
}
