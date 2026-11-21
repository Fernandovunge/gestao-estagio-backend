package com.insutec.gestao_estagios.identity.service;

import org.springframework.stereotype.Component;

import java.util.Optional;

/** Provisório até à mudança de email por link (Task 4 do plano 2026-11-21): nenhuma conta tem email por confirmar. */
@Component
class SemAlteracaoEmail implements AlteracaoEmailConsulta {

    @Override
    public Optional<String> pendente(Long usuarioId) {
        return Optional.empty();
    }
}
