package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.MapaMentalDto;
import br.com.nord_tool_backend.form.MapaMentalForm;

import java.util.List;

/** Mapas mentais (FUNC-11): LIVRE são pessoais (Ferramentas); FLUXO é o Fluxo de atividades da equipe (Organizacional). */
public interface MapaMentalService {

    List<MapaMentalDto> listar(String tipo);

    MapaMentalDto abrir(Long id);

    MapaMentalDto criar(MapaMentalForm form);

    /** Salva título e conteúdo; devolve o mapa sem o conteúdo (a tela já o tem), com a versão nova. */
    MapaMentalDto salvar(Long id, MapaMentalForm form);

    void excluir(Long id);
}
