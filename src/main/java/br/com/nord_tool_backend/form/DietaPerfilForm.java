package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

/**
 * Dados da calculadora de dieta (um perfil por usuário). Os cálculos ficam na tela; as metas manuais,
 * quando preenchidas, substituem as calculadas. Também é o formato devolvido.
 */
@Data
public class DietaPerfilForm {
    @NotNull(message = "Informe o peso atual")
    @DecimalMin(value = "20", message = "Peso: de 20 a 400 kg")
    @DecimalMax(value = "400", message = "Peso: de 20 a 400 kg")
    private BigDecimal nrPesoKg;

    @NotNull(message = "Informe a altura")
    @Min(value = 100, message = "Altura: de 100 a 250 cm")
    @Max(value = 250, message = "Altura: de 100 a 250 cm")
    private Integer nrAlturaCm;

    @NotNull(message = "Informe a idade")
    @Min(value = 14, message = "Idade: de 14 a 100 anos")
    @Max(value = 100, message = "Idade: de 14 a 100 anos")
    private Integer nrIdade;

    @NotNull(message = "Informe o sexo")
    @Pattern(regexp = "[MF]", message = "Sexo: M ou F")
    private String cdSexo;

    @DecimalMin(value = "20", message = "Peso desejado: de 20 a 400 kg")
    @DecimalMax(value = "400", message = "Peso desejado: de 20 a 400 kg")
    private BigDecimal nrPesoMetaKg;

    @NotNull(message = "Informe os dias de treino por semana")
    @Min(value = 0, message = "Dias de treino: de 0 a 7")
    @Max(value = 7, message = "Dias de treino: de 0 a 7")
    private Integer nrDiasTreino;

    @NotNull(message = "Informe o nível de atividade")
    @Pattern(regexp = "sedentario|leve|moderado|alto|muito-alto", message = "Nível de atividade inválido")
    private String cdAtividade;

    @Min(value = 800, message = "Meta de calorias: de 800 a 8000")
    @Max(value = 8000, message = "Meta de calorias: de 800 a 8000")
    private Integer nrMetaKcal;

    @Min(value = 0, message = "Meta de proteína: de 0 a 1000 g")
    @Max(value = 1000, message = "Meta de proteína: de 0 a 1000 g")
    private Integer nrMetaProteinaG;

    @Min(value = 0, message = "Meta de carboidrato: de 0 a 1000 g")
    @Max(value = 1000, message = "Meta de carboidrato: de 0 a 1000 g")
    private Integer nrMetaCarboidratoG;

    @Min(value = 0, message = "Meta de gordura: de 0 a 1000 g")
    @Max(value = 1000, message = "Meta de gordura: de 0 a 1000 g")
    private Integer nrMetaGorduraG;
}
