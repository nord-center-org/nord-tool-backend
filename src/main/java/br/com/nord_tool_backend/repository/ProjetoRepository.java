package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.ProjetoDto;

import java.time.LocalDateTime;
import java.util.List;

public interface ProjetoRepository {
    List<ProjetoDto.Pessoa> pessoasAtivas(Long idObra);

    List<ProjetoDto.Entrega> entregas(Long idObra);

    Long inserir(Long idObra, String projeto, String disciplina, String folha, String pessoa, String funcao, String observacao, Long idUsuario, LocalDateTime agora);

    int excluir(Long idObra, Long id);
}
