package br.com.nord_tool_backend.dto;

import br.com.nord_tool_backend.domain.PerfilPermissao;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data @AllArgsConstructor @NoArgsConstructor
public class UsuarioDto {
    private Long id;
    private String nome;
    private String email;
    private String perfil;
    private List<PerfilPermissao> permissoes;
    /** SPEC-20: textos legais com versão nova ainda não aceita (preenchido em /auth/me). */
    private List<String> documentosPendentes = List.of();

    public UsuarioDto(Long id, String nome, String email, String perfil, List<PerfilPermissao> permissoes) {
        this(id, nome, email, perfil, permissoes, List.of());
    }
}
