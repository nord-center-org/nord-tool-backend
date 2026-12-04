package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.form.MarketingRenderForm;
import lombok.Value;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

public interface MarketingRenderService {
    Trabalho criar(MarketingRenderForm form) throws IOException;
    List<Trabalho> listar() throws IOException;
    Path artefato(String id, String nome);

    @Value
    class Trabalho {
        String id;
        String estado;
        String gancho;
        Instant criadoEm;
    }
}
