package br.com.nord_tool_backend.form;

import br.com.nord_tool_backend.domain.Colaborador;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ColaboradorForm {
    @NotBlank(message = "Nome é obrigatório")
    @Size(max = 100, message = "Nome deve ter no máximo 100 caracteres")
    private String nmColaborador;

    @Size(max = 11, message = "Celular deve ter no máximo 11 dígitos")
    @Pattern(regexp = "\\d{10,11}", message = "Celular deve conter 10 ou 11 dígitos")
    private String nrCelular;

    @NotNull(message = "Empresa é obrigatória")
    private Integer idEmpresa;

    @NotNull(message = "Cargo é obrigatório")
    private Integer idCargo;

    @NotNull(message = "Permissão é obrigatória")
    private Integer idPermissao;

    public Colaborador converterToDomain(Long id) {
        return Colaborador.builder()
                .id(id)
                .nmColaborador(nmColaborador)
                .nrCelular(nrCelular)
                .idEmpresa(idEmpresa)
                .idCargo(idCargo)
                .idPermissao(idPermissao)
                .build();
    }
}
