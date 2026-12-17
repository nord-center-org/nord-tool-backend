package br.com.nord_tool_backend.repository;

import br.com.nord_tool_backend.domain.FiltroHistoricoControleChaves;
import br.com.nord_tool_backend.domain.ItemControleChavesConsulta;
import br.com.nord_tool_backend.domain.ObraControleChaves;
import br.com.nord_tool_backend.domain.RequisicaoChave;
import br.com.nord_tool_backend.domain.RequisicaoChaveConsulta;
import br.com.nord_tool_backend.dto.PessoaControleChavesDto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Persistência do Controle de Chaves. Tudo que lista ou conta aplica o escopo de fases da pessoa logada;
 * {@code fasesObra} nulo = sem filtro de obra; com valores = só essas fases (ferramenta sem fase entra sempre).
 */
public interface ControleChavesRepository {
    List<ObraControleChaves> listarObras();
    /** Fases do escopo que correspondem à obra guardada na tela (id da fase ou sigla antiga, ex.: N1). */
    List<Long> fasesDaObra(String idObra);
    /** Usuários ativos que podem retirar (base única). */
    List<PessoaControleChavesDto> listarPessoas();
    boolean usuarioAtivo(Long idUsuario);
    Optional<Long> cargoDoUsuario(Long idUsuario);
    /** O apartamento (ou a ferramenta) está numa fase que a pessoa pode ver? */
    boolean itemNoEscopo(Long idApartamento, Long idFerramenta);
    /** {@code grupo}: vazio (todos), QUADRO ou ENTREGUE. */
    List<ItemControleChavesConsulta> listarApartamentos(String buscaLike, String grupo, List<Long> fasesObra, int limite, long offset);
    List<ItemControleChavesConsulta> listarFerramentas(String buscaLike, List<Long> fasesObra, int limite, long offset);
    long contarChavesEmCampo(List<Long> fasesObra);
    long contarChavesNoQuadro(List<Long> fasesObra);
    long contarChavesEntregues(List<Long> fasesObra);
    /** Retiradas abertas, da mais antiga para a mais nova. */
    List<RequisicaoChaveConsulta> listarAbertas(List<Long> fasesObra, int limite);
    List<RequisicaoChaveConsulta> listarHistorico(FiltroHistoricoControleChaves filtro);
    long contarHistorico(FiltroHistoricoControleChaves filtro);
    RequisicaoChaveConsulta buscarPorId(Long idRequisicao);
    /** Retirada aberta pelo código (RET-...), pelo número ou pelo nome do apartamento (etiqueta QR). */
    Optional<RequisicaoChaveConsulta> buscarAbertaPorCodigo(String codigo, Long numero);
    /** Retirada aberta do mesmo apartamento ou ferramenta, se houver. */
    Optional<RequisicaoChaveConsulta> itemEmCampo(Long idApartamento, Long idFerramenta);
    Long proximoIdRequisicao();
    Long criarRetirada(RequisicaoChave requisicaoChave);
    void receberRetirada(Long idRequisicao, Long idUserRecebimento, Long idUserDevolucao, LocalDateTime dtRecebimento,
                         String nmStatusRequisicao);
    void cancelarRetirada(Long idRequisicao, Long idUsuarioCancelamento, LocalDateTime dtCancelamento, String txMotivo);
    /** Retiradas que passaram da previsão e ainda não avisaram ninguém (sem escopo: roda no servidor). */
    List<RequisicaoChaveConsulta> listarAtrasadasSemAviso(LocalDateTime agora);
    /** Marca o aviso; devolve falso se outra instância já marcou (não avisa duas vezes). */
    boolean marcarAvisoAtraso(Long idRequisicao, LocalDateTime dtAviso);
}
