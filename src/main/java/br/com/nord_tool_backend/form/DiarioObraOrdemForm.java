package br.com.nord_tool_backend.form;

import lombok.Data;

import java.util.List;

/** Nova ordem das fotos do dia: todos os ids das fotos, da primeira à última. */
@Data
public class DiarioObraOrdemForm {
    private List<Long> ids;
}
