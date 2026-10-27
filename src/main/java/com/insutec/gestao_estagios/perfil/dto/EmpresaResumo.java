package com.insutec.gestao_estagios.perfil.dto;

import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;

public record EmpresaResumo(Long id, String nome, EstadoAprovacaoEmpresa estadoAprovacao) {

    public static EmpresaResumo de(Empresa empresa) {
        return new EmpresaResumo(empresa.getId(), empresa.getNome(), empresa.getEstadoAprovacao());
    }
}
