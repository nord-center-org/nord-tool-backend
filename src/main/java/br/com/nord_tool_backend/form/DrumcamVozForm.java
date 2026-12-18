package br.com.nord_tool_backend.form;

import lombok.Data;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Criar ou entrar numa Sala de Voz. {@code retomar} é o id que a pessoa já tinha na sala (reconexão). */
@Data
public class DrumcamVozForm {
    @Size(max = 60, message = "Nome grande demais")
    private String nome;

    @Size(max = 60, message = "Título da sala grande demais")
    private String tituloSala;

    private Boolean listada;

    @Pattern(regexp = "^[A-Za-z0-9_-]{1,40}$", message = "Participante inválido")
    private String retomar;
}
