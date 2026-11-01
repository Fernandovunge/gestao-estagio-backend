package com.insutec.gestao_estagios.avaliacao.dto;

import com.insutec.gestao_estagios.empresas.entity.TipoEmpresa;
import jakarta.validation.constraints.Size;

/** Dados da empresa pedidos no cabeçalho da ficha; só preenchem os que estiverem vazios. */
public record DadosEmpresaRequest(
        TipoEmpresa tipo,
        @Size(max = 120, message = "O setor não pode exceder 120 caracteres.") String setorAtividade,
        @Size(max = 120, message = "A localidade não pode exceder 120 caracteres.") String localidade) {
}
