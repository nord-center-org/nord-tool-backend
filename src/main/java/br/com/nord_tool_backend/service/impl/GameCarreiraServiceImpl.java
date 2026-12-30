package br.com.nord_tool_backend.service.impl;

import org.springframework.transaction.annotation.Transactional;
import br.com.nord_tool_backend.dto.GameCarreiraDto;
import br.com.nord_tool_backend.dto.GameCarreiraDto.Melhorias;
import br.com.nord_tool_backend.exception.ConflitoException;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.form.GameCarreiraForm;
import br.com.nord_tool_backend.repository.GameCarreiraRepository;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.GameCarreiraService;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.UnaryOperator;

/** Campeonatos individuais: resultado local, pontos e créditos de jogo calculados no servidor. */
@Service
@RequiredArgsConstructor
public class GameCarreiraServiceImpl implements GameCarreiraService {
    private static final String JOGO = "f1";
    private static final int CAMPEONATOS = 3;
    private static final int ETAPAS = 3;
    private static final int PILOTOS = 6;
    private static final int NIVEL_MAXIMO = 3;
    private static final int PRECO_NIVEL = 300;
    private static final int[] PONTOS = {25, 18, 15, 12, 10, 8};
    private static final int[] CREDITOS_VIRTUAIS = {420, 330, 260, 200, 160, 120};
    private static final String REVISAO_DIVERGENTE = "A carreira foi alterada. Recarregue para continuar.";

    private final AutorizacaoService autorizacao;
    private final GameCarreiraRepository repository;

    @Override
    @Transactional(readOnly = true)
    public GameCarreiraDto minha() {
        Long eu = autorizacao.exigir(Modulo.GAMES, Acao.LEITURA).getId();
        return carregar(eu);
    }

    @Override
    public GameCarreiraDto registrarResultado(GameCarreiraForm.Resultado form) {
        return alterar(form.getRevisao(), atual -> {
            if (atual.getEtapa() >= ETAPAS) throw new ConflitoException("O campeonato já terminou.");
            List<Integer> ordem = form.getOrdem();
            validarOrdem(ordem);
            List<Integer> pontos = new ArrayList<>(atual.getClassificacao());
            for (int pos = 0; pos < PILOTOS; pos++) {
                int idPiloto = ordem.get(pos);
                pontos.set(idPiloto, pontos.get(idPiloto) + PONTOS[pos]);
            }
            int saldo = atual.getSaldo() + CREDITOS_VIRTUAIS[ordem.indexOf(0)];
            return new GameCarreiraDto(atual.getCampeonato(), atual.getEtapa() + 1, saldo,
                    pontos, atual.getMelhorias(), atual.getRevisao() + 1);
        });
    }

    @Override
    public GameCarreiraDto comprarMelhoria(GameCarreiraForm.Melhoria form) {
        return alterar(form.getRevisao(), atual -> {
            Melhorias anterior = atual.getMelhorias();
            int nivel = nivel(anterior, form.getTipo());
            if (nivel >= NIVEL_MAXIMO) throw new ConflitoException("Esta melhoria já está no nível máximo.");
            int custo = PRECO_NIVEL * (nivel + 1);
            if (atual.getSaldo() < custo) throw new ConflitoException("Créditos virtuais insuficientes.");
            String tipo = form.getTipo();
            Melhorias nova = new Melhorias("motor".equals(tipo) ? nivel + 1 : anterior.getMotor(),
                    "aderencia".equals(tipo) ? nivel + 1 : anterior.getAderencia(),
                    "turbo".equals(tipo) ? nivel + 1 : anterior.getTurbo());
            return new GameCarreiraDto(atual.getCampeonato(), atual.getEtapa(), atual.getSaldo() - custo,
                    atual.getClassificacao(), nova, atual.getRevisao() + 1);
        });
    }

    @Override
    public GameCarreiraDto avancar(GameCarreiraForm form) {
        return alterar(form.getRevisao(), atual -> {
            if (atual.getEtapa() != ETAPAS) throw new ConflitoException("Termine o campeonato atual primeiro.");
            if (atual.getCampeonato() + 1 >= CAMPEONATOS) throw new ConflitoException("A carreira já foi concluída.");
            return new GameCarreiraDto(atual.getCampeonato() + 1, 0, atual.getSaldo(),
                    Collections.nCopies(PILOTOS, 0), atual.getMelhorias(), atual.getRevisao() + 1);
        });
    }

    private GameCarreiraDto carregar(Long idUsuario) {
        return repository.buscar(idUsuario, JOGO).orElseGet(() -> new GameCarreiraDto(0, 0, 0,
                Collections.nCopies(PILOTOS, 0), new Melhorias(0, 0, 0), 0));
    }

    private GameCarreiraDto alterar(Long revisao, UnaryOperator<GameCarreiraDto> operacao) {
        Long eu = autorizacao.exigir(Modulo.GAMES, Acao.ESCRITA).getId();
        if (revisao == null || revisao < 0) throw new EntradaInvalidaException("Informe uma revisão válida.");
        GameCarreiraDto atual = carregar(eu);
        if (revisao.longValue() != atual.getRevisao()) throw new ConflitoException(REVISAO_DIVERGENTE);
        GameCarreiraDto resultado = operacao.apply(atual);
        if (!repository.gravar(eu, JOGO, atual.getRevisao(), resultado)) throw new ConflitoException(REVISAO_DIVERGENTE);
        return resultado;
    }

    private static void validarOrdem(List<Integer> ordem) {
        if (ordem == null || ordem.size() != PILOTOS) throw new EntradaInvalidaException("Informe os seis pilotos.");
        boolean[] jaVisto = new boolean[PILOTOS];
        for (Integer id : ordem) {
            if (id == null || id < 0 || id >= PILOTOS || jaVisto[id]) {
                throw new EntradaInvalidaException("Cada piloto deve aparecer uma vez, de 0 a 5.");
            }
            jaVisto[id] = true;
        }
    }

    private static int nivel(Melhorias melhorias, String tipo) {
        if ("motor".equals(tipo)) return melhorias.getMotor();
        if ("aderencia".equals(tipo)) return melhorias.getAderencia();
        if ("turbo".equals(tipo)) return melhorias.getTurbo();
        throw new EntradaInvalidaException("Melhoria inválida.");
    }
}
