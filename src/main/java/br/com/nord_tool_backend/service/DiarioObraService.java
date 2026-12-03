package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.DiarioObraDto;
import br.com.nord_tool_backend.dto.DiarioObraFotoDto;
import br.com.nord_tool_backend.form.DiarioObraForm;
import br.com.nord_tool_backend.form.DiarioObraFotoForm;
import br.com.nord_tool_backend.storage.ArquivoDownload;

import java.time.LocalDate;
import java.util.List;

public interface DiarioObraService {

    List<DiarioObraDto> listar(LocalDate de, LocalDate ate);

    /** Os dias do período com as fotos, do mais antigo ao mais novo (PDF de vários dias e vídeo de evolução). */
    List<DiarioObraDto> periodo(LocalDate de, LocalDate ate);

    DiarioObraDto abrir(Long id);

    DiarioObraDto abrirDia(DiarioObraForm form);

    DiarioObraDto alterarResumo(Long id, DiarioObraForm form);

    DiarioObraFotoDto adicionarFoto(Long id, String nome, byte[] bytes, String legenda);

    DiarioObraFotoDto alterarFoto(Long idFoto, DiarioObraFotoForm form);

    void excluirFoto(Long idFoto);

    ArquivoDownload baixarFoto(Long idFoto);

    DiarioObraDto fechar(Long id, String nome, byte[] pdf);

    DiarioObraDto reabrir(Long id);

    ArquivoDownload baixarPdf(Long id);

    void excluir(Long id);
}
