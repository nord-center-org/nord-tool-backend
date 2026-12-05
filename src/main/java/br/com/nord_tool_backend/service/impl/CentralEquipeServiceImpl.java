package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.CentralEquipeModoDto;
import br.com.nord_tool_backend.dto.CentralIntegranteDto;
import br.com.nord_tool_backend.repository.CentralEquipeRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.CentralEquipeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CentralEquipeServiceImpl implements CentralEquipeService {
    private final CentralEquipeRepository repository;
    private final AutorizacaoService autorizacao;

    @Override
    @Transactional(readOnly = true)
    public List<CentralIntegranteDto> listarIntegrantes() {
        autorizacao.exigir(Modulo.CENTRAL_EQUIPE, Acao.LEITURA);
        return repository.listarAtivos();
    }

    @Override
    public CentralEquipeModoDto modo() {
        autorizacao.exigir(Modulo.CENTRAL_EQUIPE, Acao.LEITURA);
        return new CentralEquipeModoDto("SIMULADO");
    }
}
