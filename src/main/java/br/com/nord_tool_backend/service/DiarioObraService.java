package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.DiarioObraDto;
import br.com.nord_tool_backend.dto.DiarioObraFotoDto;
import br.com.nord_tool_backend.form.DiarioObraForm;
import br.com.nord_tool_backend.form.DiarioObraFotoForm;
import br.com.nord_tool_backend.form.DiarioObraOrdemForm;
import br.com.nord_tool_backend.form.DiarioObraReaberturaForm;
import br.com.nord_tool_backend.storage.ArquivoDownload;

import java.time.LocalDate;
import java.util.List;

public interface DiarioObraService {

    /** Dias da obra; com {@code q}, só os que têm o texto no resumo ou numa legenda (sem diferenciar acento e maiúscula). */
    List<DiarioObraDto> listar(LocalDate de, LocalDate ate, String q);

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

    /** Reabre o dia fechado (ADMIN do diário) com o motivo; o PDF que valia fica guardado no histórico. */
    DiarioObraDto reabrir(Long id, DiarioObraReaberturaForm form);

    ArquivoDownload baixarPdf(Long id);

    /** PDF guardado numa linha do histórico do dia (versões anteriores, depois de reabrir). */
    ArquivoDownload baixarPdfDoEvento(Long id, Long idEvento);

    /** Nova ordem das fotos do dia aberto (todas as fotos, da primeira à última). */
    DiarioObraDto ordenarFotos(Long id, DiarioObraOrdemForm form);

    /** Lembrete do fim da tarde: avisa quem tem ESCRITA nas obras que usam o diário e não registraram hoje (agendado). */
    void lembrarDiaSemRegistro();

    void excluir(Long id);
}
