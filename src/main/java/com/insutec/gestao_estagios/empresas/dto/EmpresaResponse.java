package com.insutec.gestao_estagios.empresas.dto;

import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;

import java.time.Instant;

public record EmpresaResponse(
        Long id,
        String nome,
        String nif,
        String emailContacto,
        String telefone,
        String endereco,
        String setorAtividade,
        String descricao,
        EstadoAprovacaoEmpresa estadoAprovacao,
        Boolean contaAtiva,
        String emailResponsavel,
        String nomeAprovador,
        Instant aprovadaEm,
        Instant criadoEm,
        Instant atualizadoEm
) {
}
