package com.insutec.gestao_estagios.perfil.dto;

import com.insutec.gestao_estagios.estudantes.dto.PerfilEstudanteResponse;
import com.insutec.gestao_estagios.orientadores.dto.OrientadorResponse;
import com.insutec.gestao_estagios.supervisores.dto.SupervisorResponse;

import java.util.Set;

/** Utilizador autenticado. Os campos que não se aplicam ao papel vêm a null. */
public record MeResponse(
        Long id,
        String nomeCompleto,
        String email,
        Set<String> papeis,
        InstituicaoResumo instituicao,
        PerfilEstudanteResponse estudante,
        OrientadorResponse orientador,
        SupervisorResponse supervisor,
        EmpresaResumo empresa,
        /** Só para o estudante com um estágio externo PENDENTE ou APROVADO. */
        EstagioExternoResumo estagioExterno
) {
    public record EstagioExternoResumo(String estado) {
    }

}
