package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.FinanceiroRecorrenteSugeridoDto;

import java.util.List;

/** SPEC-39 E07: o que se repete todo mês nos lançamentos e ainda não virou recorrência. */
public interface FinanceiroRecorrenteService {

    /** Olha os últimos 6 meses (o atual incluído). {@code idPessoa} nulo = todos. */
    List<FinanceiroRecorrenteSugeridoDto> sugeridos(Long idPessoa);
}
