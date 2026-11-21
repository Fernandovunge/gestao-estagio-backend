package com.insutec.gestao_estagios.identity.service;

import java.util.Optional;

/** O email por confirmar de uma conta (preenchido pela mudança de email confirmada por link). */
public interface AlteracaoEmailConsulta {

    Optional<String> pendente(Long usuarioId);
}
