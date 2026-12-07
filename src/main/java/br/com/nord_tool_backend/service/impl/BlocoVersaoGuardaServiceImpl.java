package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.repository.BlocoVersaoRepository;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.BlocoVersaoGuardaService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class BlocoVersaoGuardaServiceImpl implements BlocoVersaoGuardaService {

    /** Mesmo autor salvando seguido: no máximo uma versão a cada tantos minutos. */
    static final int MINUTOS_ENTRE_VERSOES = 10;
    /** Encolher mais que isso (o novo tem menos de 90% do anterior) sempre guarda: é como um texto some. */
    static final double ENCOLHEU = 0.9;

    private final BlocoVersaoRepository repository;

    @Override
    public void antesDeSalvar(String recurso, Long id, int nrVersao, String antes, String depois, UsuarioAutenticado autor, int manter) {
        if (antes == null || antes.isEmpty() || depois == null || antes.equals(depois)) return;
        boolean encolheu = depois.length() < antes.length() * ENCOLHEU;
        Optional<BlocoVersaoRepository.UltimaVersao> ultima = repository.ultima(recurso, id, MINUTOS_ENTRE_VERSOES);
        // Essa versão do arquivo já está guardada (ao restaurar, por exemplo).
        if (ultima.isPresent() && Objects.equals(ultima.get().nrVersao(), nrVersao)) return;
        boolean outraPessoa = ultima.isPresent() && !Objects.equals(ultima.get().idAutor(), autor.getId());
        boolean faz = !ultima.isPresent() || !ultima.get().recente();
        if (encolheu || outraPessoa || faz) guardar(recurso, id, nrVersao, antes, autor, manter);
    }

    @Override
    public void guardar(String recurso, Long id, int nrVersao, String conteudo, UsuarioAutenticado autor, int manter) {
        if (conteudo == null || conteudo.isEmpty()) return;
        repository.inserir(recurso, id, nrVersao, conteudo, autor.getId());
        repository.podar(recurso, id, manter);
    }

    @Override
    public void apagar(String recurso, Long id) {
        repository.apagarDoRecurso(recurso, id);
    }
}
