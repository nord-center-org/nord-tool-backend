package br.com.nord_tool_backend.service;

import br.com.nord_tool_backend.dto.FvDto;
import br.com.nord_tool_backend.form.FvConfigForm;
import br.com.nord_tool_backend.form.FvIniciosForm;
import br.com.nord_tool_backend.form.FvRegistroForm;

import java.util.List;

public interface FvService {
    List<FvDto.ConfigCiclo> config();

    FvDto.ConfigCiclo configurar(String ciclo, FvConfigForm form);

    FvDto.Inicios registrarInicios(FvIniciosForm form);

    List<FvDto.Inicio> inicios();

    List<FvDto.Registro> registros();

    FvDto.Registro cadastrar(FvRegistroForm form);

    FvDto.Registro alterar(Long id, FvRegistroForm form);

    void excluir(Long id);
}
