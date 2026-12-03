package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.MapaMentalDto;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface MapaMentalRepository {

    List<MapaMentalDto> listar(String tipo, Long idUsuario);

    Optional<MapaMentalDto> buscar(Long id);

    long contar(Long idUsuario);

    Long inserir(Long idUsuario, String tipo, String titulo, String conteudo);

    int alterar(Long id, Long idUsuario, String titulo, String conteudo, Integer nrVersao);

    void excluir(Long id);

    /** Uma etapa do Fluxo de atividades como item do Cronograma semanal. */
    final class EtapaCronograma {
        private final String cdNo;
        private final String nome;
        private final LocalDate prazo;
        private final String status;
        private final String observacao;
        private final String tag;

        public EtapaCronograma(String cdNo, String nome, LocalDate prazo, String status, String observacao, String tag) {
            this.cdNo = cdNo;
            this.nome = nome;
            this.prazo = prazo;
            this.status = status;
            this.observacao = observacao;
            this.tag = tag;
        }

        public String cdNo() { return cdNo; }
        public String nome() { return nome; }
        public LocalDate prazo() { return prazo; }
        public String status() { return status; }
        public String observacao() { return observacao; }
        public String tag() { return tag; }
    }

    /** Nó do mapa → item do cronograma ligado a ele. */
    Map<String, Long> ligacoesCronograma(Long idMapa);

    Long inserirItemCronograma(Long idDono, EtapaCronograma etapa);

    void alterarItemCronograma(Long idCronograma, EtapaCronograma etapa);

    void ligarCronograma(Long idMapa, String cdNo, Long idCronograma);

    void excluirItensCronograma(Collection<Long> ids);
}
