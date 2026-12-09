package br.com.nord_tool_backend.domain;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter @Setter @NoArgsConstructor
public class Usuario extends GlobalDomain {
    private String nmEmail;
    private String nmNome;
    private String nmSenhaHash;
    private Long idPerfil;
    private String cdPerfil;
    private Boolean inAtivo;
    private Integer nrFalhasLogin;
    private LocalDateTime dhBloqueadoAte;
    private LocalDateTime dhUltimoLogin;
    /** Incrementada na troca de senha (e em revogações): tokens com versão anterior deixam de valer. */
    private Integer nrVersaoSessao;
    private String nrCelular;
    private Integer idEmpresa;
    private String nmEmpresa;
    private Integer idCargo;
    private String nmCargo;
    /** Colaborador antigo (tabela users) vinculado a este usuário. */
    private Integer idUserLegado;
    /** PENDENTE, APROVADO ou RECUSADO. */
    private String cdSituacaoCadastro;
    private Long idObraSolicitada;
    private String nmObraSolicitada;
    private Long idSuperior;
    /** Senha resetada pelo admin: entra com a provisória e cria a nova no mesmo login. */
    private Boolean inTrocarSenha;
    private LocalDateTime dhSenhaProvisoriaAte;
    /** Quando o e-mail foi confirmado pelo link (acessos v4); nulo = ainda não confirmado. */
    private LocalDateTime dhEmailConfirmado;
    private LocalDateTime dhCriacao;
}
