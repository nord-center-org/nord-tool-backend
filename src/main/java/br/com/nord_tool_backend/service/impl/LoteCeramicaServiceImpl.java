package br.com.nord_tool_backend.service.impl;

import br.com.nord_tool_backend.dto.LoteCeramicaDto;
import br.com.nord_tool_backend.exception.EntradaInvalidaException;
import br.com.nord_tool_backend.exception.NaoEncontradoException;
import br.com.nord_tool_backend.form.LoteCeramicaForm;
import br.com.nord_tool_backend.repository.LoteCeramicaRepository;
import br.com.nord_tool_backend.security.Acao;
import br.com.nord_tool_backend.security.Modulo;
import br.com.nord_tool_backend.security.UsuarioAutenticado;
import br.com.nord_tool_backend.service.AutorizacaoService;
import br.com.nord_tool_backend.service.ContextoFaseService;
import br.com.nord_tool_backend.service.LoteCeramicaService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;

/** Lotes de cerâmica da obra escolhida (X-Obra), dentro do módulo Mapeamentos. */
@Service
@RequiredArgsConstructor
public class LoteCeramicaServiceImpl implements LoteCeramicaService {

    static final List<String> STATUS = Arrays.asList("Em estoque", "Em aplicação", "Aplicado", "Reprovado");

    private final LoteCeramicaRepository repository;
    private final AutorizacaoService autorizacao;
    private final ContextoFaseService contexto;

    @Override
    @Transactional(readOnly = true)
    public List<LoteCeramicaDto> listar() {
        autorizacao.exigir(Modulo.MAPEAMENTOS, Acao.LEITURA);
        return repository.listar(contexto.obraEscolhida());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LoteCeramicaDto criar(LoteCeramicaForm form) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.MAPEAMENTOS, Acao.ESCRITA);
        validar(form);
        Long obra = contexto.obraEscolhida();
        Long id = repository.inserir(obra, form, u.getId());
        return repository.buscar(id, obra).orElseThrow(() -> new NaoEncontradoException("Lote não encontrado"));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LoteCeramicaDto alterar(Long id, LoteCeramicaForm form) {
        UsuarioAutenticado u = autorizacao.exigir(Modulo.MAPEAMENTOS, Acao.ESCRITA);
        validar(form);
        Long obra = contexto.obraEscolhida();
        if (repository.alterar(id, obra, form, u.getId()) == 0) throw new NaoEncontradoException("Lote não encontrado nesta obra");
        return repository.buscar(id, obra).orElseThrow(() -> new NaoEncontradoException("Lote não encontrado"));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void excluir(Long id) {
        autorizacao.exigir(Modulo.MAPEAMENTOS, Acao.ESCRITA);
        if (repository.excluir(id, contexto.obraEscolhida()) == 0) throw new NaoEncontradoException("Lote não encontrado nesta obra");
    }

    /** As mesmas regras da tela (utils/loteCeramica.ts validar). */
    static void validar(LoteCeramicaForm f) {
        if (!STATUS.contains(f.getStatus())) throw new EntradaInvalidaException("Status inválido");
        if (f.getQtdAplicada().compareTo(f.getQtdRecebida()) > 0) {
            throw new EntradaInvalidaException("A quantidade aplicada não pode passar da recebida");
        }
        LocalDate fab = data(f.getDataFabricacao(), "fabricação");
        LocalDate rec = data(f.getDataRecebimento(), "recebimento");
        if (fab != null && rec != null && rec.isBefore(fab)) {
            throw new EntradaInvalidaException("O recebimento não pode ser antes da fabricação");
        }
    }

    private static LocalDate data(String valor, String nome) {
        if (valor == null || valor.trim().isEmpty()) return null;
        try {
            return LocalDate.parse(valor.trim());
        } catch (DateTimeParseException e) {
            throw new EntradaInvalidaException("Data de " + nome + " inválida");
        }
    }
}
