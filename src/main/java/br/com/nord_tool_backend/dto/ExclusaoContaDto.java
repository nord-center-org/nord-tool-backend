package br.com.nord_tool_backend.dto;

/** SPEC-20 E05: situação do pedido de exclusão. Sem pedido em aberto, as datas vêm nulas. */
public record ExclusaoContaDto(boolean pendente, String pedidoEm, String cancelavelAte) {
}
