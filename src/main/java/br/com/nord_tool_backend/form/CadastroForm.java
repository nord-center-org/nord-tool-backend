package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@Data
public class CadastroForm {
    @NotBlank(message = "Informe o seu nome")
    @Size(max = 150, message = "O nome deve ter no máximo 150 caracteres")
    private String nmNome;

    @NotBlank(message = "Informe o e-mail")
    @Email(message = "E-mail inválido")
    @Size(max = 150, message = "E-mail inválido")
    private String nmEmail;

    @Pattern(regexp = "^$|^[0-9()+\\- ]{8,20}$", message = "Celular inválido")
    private String nrCelular;

    /** Opcional: sem código, o administrador escolhe a obra e as fases ao aprovar. */
    @Size(max = 20, message = "Código da obra inválido")
    private String cdObra;

    @NotBlank(message = "Informe a senha")
    @Size(max = 200, message = "Senha inválida")
    private String senha;

    /** SPEC-20: versões da Política de Privacidade e dos Termos de Uso que a pessoa leu e aceitou. */
    @Positive(message = "Versão inválida")
    private Integer versaoPrivacidade;

    @Positive(message = "Versão inválida")
    private Integer versaoTermosUso;
}
