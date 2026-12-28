package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.ProjetoDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.ProjetoEntregaForm;
import br.com.nord_tool_backend.repository.ProjetoRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.ContextoFaseService;
import br.com.nord_tool_backend.service.ProjetoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

/**
 * Controle de projetos da obra escolhida: para quem cada folha foi liberada. "Liberado para" só aceita quem está
 * ativo no TRC da obra (FUNC-12), o que evita o mesmo nome escrito de jeitos diferentes; a ordem da entrega vem da consulta.
 */
@Service
@RequiredArgsConstructor
public class ProjetoServiceImpl implements ProjetoService {

    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private final ProjetoRepository repository;
    private final AutorizacaoService autorizacao;
    private final ContextoFaseService contexto;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<ProjetoDto.Pessoa> pessoas() {
        autorizacao.exigir(Modulo.PROJETOS, Acao.LEITURA);
        return repository.pessoasAtivas(contexto.obraEscolhida());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProjetoDto.Entrega> entregas() {
        autorizacao.exigir(Modulo.PROJETOS, Acao.LEITURA);
        return repository.entregas(contexto.obraEscolhida());
    }

    @Override
    @Transactional
    public ProjetoDto.Entrega registrar(ProjetoEntregaForm form) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.PROJETOS, Acao.ESCRITA);
        Long obra = contexto.obraEscolhida();
        String alvo = chave(form.getLiberadoPara());
        ProjetoDto.Pessoa pessoa = repository.pessoasAtivas(obra).stream()
                .filter(p -> chave(p.getNmFuncionario()).equals(alvo))
                .findFirst()
                .orElseThrow(() -> new EntradaInvalidaException("Escolha um nome da lista: só quem está ativo no TRC da obra pode receber a folha"));
        LocalDateTime agora = LocalDateTime.now(clock.withZone(FUSO)).withNano(0);
        Long id = repository.inserir(obra, limpo(form.getProjeto()), limpo(form.getDisciplina()), limpo(form.getFolha()), pessoa.getNmFuncionario(),
                pessoa.getNmFuncao(), vazioNulo(form.getObservacao()), u.getId(), agora);
        return repository.entregas(obra).stream().filter(e -> e.getId().equals(id)).findFirst()
                .orElseThrow(() -> new NaoEncontradoException("Entrega não encontrada"));
    }

    @Override
    @Transactional
    public void excluir(Long id) {
        autorizacao.exigir(Modulo.PROJETOS, Acao.ESCRITA);
        if (repository.excluir(contexto.obraEscolhida(), id) == 0) throw new NaoEncontradoException("Entrega não encontrada");
    }

    static String chave(String nome) {
        return nome == null ? "" : nome.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static String limpo(String s) {
        return s.trim().replaceAll("\\s+", " ");
    }

    private static String vazioNulo(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
