package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.dto.BlocoVersaoDto;

import java.util.List;
import java.util.Optional;

/** Compartilhamento v2: versões anteriores do texto do Bloco de notas (bloco_versao). */
public interface BlocoVersaoRepository {

    /** Última versão guardada do recurso: quem salvou por cima e se foi há pouco. */
    Optional<UltimaVersao> ultima(String recurso, Long id, int minutosRecente);

    void inserir(String recurso, Long id, int nrVersao, String conteudo, Long idAutor);

    /** Mantém só as {@code manter} mais novas do recurso. */
    void podar(String recurso, Long id, int manter);

    /** Sem o conteúdo, da mais nova para a mais antiga. */
    List<BlocoVersaoDto> listar(String recurso, Long id);

    /** Com o conteúdo. */
    Optional<BlocoVersaoDto> buscar(Long idVersao);

    void apagarDoRecurso(String recurso, Long id);

    /** Última versão guardada: autor, se foi registrada nos últimos minutos e qual versão do arquivo ela é. */
    final class UltimaVersao {
        private final Long idAutor;
        private final boolean recente;
        private final Integer nrVersao;

        public UltimaVersao(Long idAutor, boolean recente, Integer nrVersao) {
            this.idAutor = idAutor;
            this.recente = recente;
            this.nrVersao = nrVersao;
        }

        /** A versão do arquivo que esta guardou. */
        public Integer nrVersao() {
            return nrVersao;
        }

        public Long idAutor() {
            return idAutor;
        }

        public boolean recente() {
            return recente;
        }
    }
}
