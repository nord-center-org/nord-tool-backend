package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.AcessoUsuarioDto;
import br.com.nord_tool_backend.dto.AcessosDto;
import br.com.nord_tool_backend.form.AcessoUsuarioForm;

public interface AcessoService {
    AcessosDto listar();
    AcessoUsuarioDto salvar(Long idUsuario, AcessoUsuarioForm form);
    /** Aprova (com as fases em que a pessoa entra) ou recusa um cadastro pendente. */
    AcessoUsuarioDto decidirCadastro(Long idUsuario, br.com.nord_tool_backend.form.DecisaoCadastroForm form);
    br.com.nord_tool_backend.dto.AcessoCargoDto salvarAcessosCargo(Integer idCargo, java.util.Map<String, String> acessos);
    /** Últimas mudanças de acesso (pessoas e cargos), da mais nova para a mais antiga. */
    java.util.List<br.com.nord_tool_backend.dto.AcessoAuditoriaDto> auditoria();
    AcessoUsuarioDto definirSuperior(Long idUsuario, Long idSuperior);
    AcessoUsuarioDto salvarDados(Long idUsuario, br.com.nord_tool_backend.form.DadosUsuarioForm form);
    /** Gera uma senha provisória; a pessoa cria a senha nova no próximo login. */
    br.com.nord_tool_backend.dto.SenhaProvisoriaDto resetarSenha(Long idUsuario);
    java.util.List<br.com.nord_tool_backend.dto.ColaboradorLegadoDto> listarColaboradoresLegados();
    /** Vincula o colaborador antigo ao usuário (null desfaz) e completa o histórico de chaves. */
    br.com.nord_tool_backend.dto.ColaboradorLegadoDto vincularColaborador(Long idUserLegado, Long idUsuario);
    /** Ids das pessoas ativas com acesso de administrador (uso interno: avisos de alterações, sem checar quem chama). */
    java.util.Set<Long> administradoresAtivos();
    /**
     * Ids das pessoas ativas com pelo menos {@code minima} no módulo (pelo perfil, pelo cargo, pelo curinga ou por
     * exceção). Uso interno, sem checar quem chama: ex.: avisar quem administra o SAC de um chamado novo.
     */
    java.util.Set<Long> ativosComAcesso(br.com.nord_tool_backend.security.Modulo modulo, br.com.nord_tool_backend.security.Acao minima);
}
