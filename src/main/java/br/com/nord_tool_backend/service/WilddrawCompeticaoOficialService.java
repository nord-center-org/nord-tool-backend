package br.com.nord_tool_backend.service;

import java.util.List;
import java.util.UUID;
import lombok.Value;
import tools.jackson.databind.JsonNode;

/** Porta de leitura e comandos da competição oficial de Wilddraw. */
public interface WilddrawCompeticaoOficialService {
    @Value class RegraVisao {String edicao;String modo;String dificuldade;String versaoRegra;String versaoMotor;String bioma;long semente;Integer limite;String perfil;}
    @Value class ReservaVisao {String contrato;UUID idTentativa;long idUsuario;RegraVisao regra;String particao;String diaBrasilia;String inicio;String expiraEm;String situacao;}
    @Value class Classificado {int posicao;String nome;int pontos;}
    @Value class Particao {RegraVisao regra;String particao;int minimoParticipacao;int topRanking;List<Classificado> ranking;}
    @Value class Visao {String contrato;String agoraServidor;String edicao;String nome;boolean edicaoAtiva;boolean usouHoje;ReservaVisao reserva;Integer pontosConfirmados;List<Particao> particoes;List<PremioVisao> meusPremios;}
    @Value class Resultado {UUID idTentativa;String particao;int pontos;}
    @Value class PremioVisao {String particao;String edicao;String tipo;Integer posicao;String id;String nome;String raridade;}

    Visao consultar(String id);
    ReservaVisao iniciar(String id, String particao);
    ReservaVisao retomar(UUID id, String particao);
    Object prefixo(UUID id);
    Object guardarPrefixo(UUID id, UUID op, long base, boolean terminal, JsonNode replay);
    Resultado finalizar(UUID id, JsonNode replay);
    void apurarPendentes();
}
