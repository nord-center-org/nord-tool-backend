package br.com.nord_tool_backend.dto;

import br.com.nord_tool_backend.domain.RequisicaoChaveConsulta;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class RetiradaControleChavesDto {
    private Long idRequisicao;
    private String cdCodigoRetirada;
    private String nmTipoItem;
    private ApartamentoControleChavesDto apartamentoControleChavesDto;
    private FerramentaControleChavesDto ferramentaControleChavesDto;
    private RetiranteControleChavesDto retiranteControleChavesDto;
    private LiberadorControleChavesDto liberadorControleChavesDto;
    private RecebedorControleChavesDto recebedorControleChavesDto;
    private String dtRetirada;
    private String dtRecebimento;
    private String nmStatusRetiradaControle;
    private String dtPrevisaoDevolucao;
    private String dsMotivo;
    private String cdLoteRetirada;
    /** Quem trouxe a chave de volta (pode não ser quem levou). */
    private Long idUserDevolucao;
    private String nmPessoaDevolucao;
    private String dtCancelamento;
    private String nmPessoaCancelamento;
    private String txMotivoCancelamento;
    /** Registro antigo com status e datas que não batem: aparece na lista com o selo "dados incompletos". */
    private Boolean inDadosIncompletos;

    public static RetiradaControleChavesDto converterToDto(RequisicaoChaveConsulta requisicaoChaveConsulta) {
        if (requisicaoChaveConsulta == null) return null;

        ApartamentoControleChavesDto apartamentoControleChavesDto = requisicaoChaveConsulta.getIdApartamentoVistoria() == null ? null
                : ApartamentoControleChavesDto.builder()
                    .idApartamentoVistoria(requisicaoChaveConsulta.getIdApartamentoVistoria())
                    .nmApartamentoVistoria(requisicaoChaveConsulta.getNmApartamentoVistoria())
                    .build();

        FerramentaControleChavesDto ferramentaControleChavesDto = requisicaoChaveConsulta.getIdFerramenta() == null ? null
                : FerramentaControleChavesDto.builder()
                    .idFerramenta(requisicaoChaveConsulta.getIdFerramenta())
                    .nmFerramenta(requisicaoChaveConsulta.getNmFerramenta())
                    .build();

        RetiranteControleChavesDto retiranteControleChavesDto = RetiranteControleChavesDto.builder()
                .idUserRetirada(requisicaoChaveConsulta.getIdUserRetirada())
                .nmPessoaRetirante(requisicaoChaveConsulta.getNmPessoaRetirante())
                .nmPermissaoRetirante(requisicaoChaveConsulta.getNmPermissaoRetirante())
                .build();

        LiberadorControleChavesDto liberadorControleChavesDto = LiberadorControleChavesDto.builder()
                .idUserLiberacao(requisicaoChaveConsulta.getIdUserLiberacao())
                .nmPessoaLiberador(requisicaoChaveConsulta.getNmPessoaLiberador())
                .nmPermissaoLiberador(requisicaoChaveConsulta.getNmPermissaoLiberador())
                .build();

        RecebedorControleChavesDto recebedorControleChavesDto = null;
        if (Boolean.TRUE.equals(requisicaoChaveConsulta.getInRecebedor()) || requisicaoChaveConsulta.getIdUserRecebimento() != null) {
            recebedorControleChavesDto = RecebedorControleChavesDto.builder()
                    .idUserRecebimento(requisicaoChaveConsulta.getIdUserRecebimento())
                    .nmPessoaRecebedor(requisicaoChaveConsulta.getNmPessoaRecebedor())
                    .nmPermissaoRecebedor(requisicaoChaveConsulta.getNmPermissaoRecebedor())
                    .build();
        }

        return RetiradaControleChavesDto.builder()
                .idRequisicao(requisicaoChaveConsulta.getIdRequisicao())
                .cdCodigoRetirada(requisicaoChaveConsulta.getCdRetirada())
                .nmTipoItem(tipoItem(requisicaoChaveConsulta.getCdTipoItemRequisicao()))
                .apartamentoControleChavesDto(apartamentoControleChavesDto)
                .ferramentaControleChavesDto(ferramentaControleChavesDto)
                .retiranteControleChavesDto(retiranteControleChavesDto)
                .liberadorControleChavesDto(liberadorControleChavesDto)
                .recebedorControleChavesDto(recebedorControleChavesDto)
                .dtRetirada(formatar(requisicaoChaveConsulta.getDtRetirada()))
                .dtRecebimento(formatar(requisicaoChaveConsulta.getDtRecebimento()))
                .nmStatusRetiradaControle(requisicaoChaveConsulta.getNmStatusRequisicao())
                .dtPrevisaoDevolucao(formatar(requisicaoChaveConsulta.getDtPrevisaoDevolucao()))
                .dsMotivo(requisicaoChaveConsulta.getDsMotivo())
                .cdLoteRetirada(requisicaoChaveConsulta.getCdLoteRetirada())
                .idUserDevolucao(requisicaoChaveConsulta.getIdUserDevolucao())
                .nmPessoaDevolucao(requisicaoChaveConsulta.getNmPessoaDevolucao())
                .dtCancelamento(formatar(requisicaoChaveConsulta.getDtCancelamento()))
                .nmPessoaCancelamento(requisicaoChaveConsulta.getNmPessoaCancelamento())
                .txMotivoCancelamento(requisicaoChaveConsulta.getTxMotivoCancelamento())
                .inDadosIncompletos(Boolean.FALSE)
                .build();
    }

    private static String formatar(LocalDateTime data) {
        return data != null ? data.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME) : null;
    }

    /** Retiradas antigas foram gravadas como vieram (ex.: "apartamento"); o front só conhece APARTAMENTO e FERRAMENTA. */
    private static String tipoItem(String valor) {
        return valor == null ? null : valor.trim().toUpperCase(Locale.ROOT);
    }
}
