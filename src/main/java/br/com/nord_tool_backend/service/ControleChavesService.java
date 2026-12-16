package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.ApartamentoControleChavesDto;
import br.com.nord_tool_backend.dto.ConfiguracaoControleChavesDto;
import br.com.nord_tool_backend.dto.DashboardControleChavesDto;
import br.com.nord_tool_backend.dto.FerramentaControleChavesDto;
import br.com.nord_tool_backend.dto.ObraControleChavesDto;
import br.com.nord_tool_backend.dto.PaginaRetiradasControleChavesDto;
import br.com.nord_tool_backend.dto.PessoaControleChavesDto;
import br.com.nord_tool_backend.dto.RetiradaControleChavesDto;
import br.com.nord_tool_backend.form.CancelamentoControleChavesForm;
import br.com.nord_tool_backend.form.ConfiguracaoControleChavesForm;
import br.com.nord_tool_backend.form.ConsultaHistoricoControleChavesForm;
import br.com.nord_tool_backend.form.NovaRetiradaControleChavesForm;
import br.com.nord_tool_backend.form.NovaRetiradaLoteControleChavesForm;
import br.com.nord_tool_backend.form.RecebimentoControleChavesForm;
import br.com.nord_tool_backend.form.RecebimentoLoteControleChavesForm;

import java.util.List;

public interface ControleChavesService {
    List<ObraControleChavesDto> listarObras();
    List<PessoaControleChavesDto> listarPessoas();
    /** {@code grupo}: vazio (todos), QUADRO ou ENTREGUE (cartões do painel). */
    List<ApartamentoControleChavesDto> listarApartamentos(String nmBusca, String idObra, String grupo, int nrQuantidadePorPagina, int nrPagina);
    List<FerramentaControleChavesDto> listarFerramentas(String nmBusca, String idObra, int nrQuantidadePorPagina, int nrPagina);
    DashboardControleChavesDto buscarDashboard(int nrLimiteAbertas, String idObra);
    PaginaRetiradasControleChavesDto listarHistorico(ConsultaHistoricoControleChavesForm consulta);
    /** Retirada em campo pelo código ditado, pelo número ou pela etiqueta QR do apartamento. */
    RetiradaControleChavesDto buscarAbertaPorCodigo(String codigo);
    RetiradaControleChavesDto criarRetirada(NovaRetiradaControleChavesForm novaRetiradaControleChavesForm);
    List<RetiradaControleChavesDto> criarRetiradaLote(NovaRetiradaLoteControleChavesForm form);
    RetiradaControleChavesDto receberRetirada(Long idRequisicao, RecebimentoControleChavesForm recebimentoControleChavesForm);
    List<RetiradaControleChavesDto> receberRetiradaLote(RecebimentoLoteControleChavesForm form);
    RetiradaControleChavesDto cancelarRetirada(Long idRequisicao, CancelamentoControleChavesForm form);
    ConfiguracaoControleChavesDto buscarConfiguracao();
    ConfiguracaoControleChavesDto salvarConfiguracao(ConfiguracaoControleChavesForm form);
    /** Rotina do servidor: avisa quem liberou quando a chave passa da previsão de devolução. */
    void avisarRetiradasAtrasadas();
}
