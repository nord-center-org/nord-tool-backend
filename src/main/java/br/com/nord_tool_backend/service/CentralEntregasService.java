package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.CentralEntregasDto;

import java.util.List;

/** Central da Equipe v2: as implementações entrando (PRs e Actions do GitHub). */
public interface CentralEntregasService {
    CentralEntregasDto entregas();
    List<CentralEntregasDto.Job> jobs(String repo, long runId);
    CentralEntregasDto.ResultadoMerge merge(String repo, int numero, String sha);
}
