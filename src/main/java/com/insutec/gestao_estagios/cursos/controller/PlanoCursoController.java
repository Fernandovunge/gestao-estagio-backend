package com.insutec.gestao_estagios.cursos.controller;

import com.insutec.gestao_estagios.cursos.dto.PlanoCursoRequest;
import com.insutec.gestao_estagios.cursos.dto.PlanoCursoResponse;
import com.insutec.gestao_estagios.cursos.service.PlanoCursoService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** O plano do curso (spec 2026-11-23): a coordenação lê e grava o plano inteiro. */
@RestController
@RequestMapping("/api/cursos/{cursoId}/plano")
@PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
public class PlanoCursoController {

    private final PlanoCursoService servico;

    public PlanoCursoController(PlanoCursoService servico) {
        this.servico = servico;
    }

    @GetMapping
    public PlanoCursoResponse obter(@PathVariable Long cursoId, Authentication autenticacao) {
        return servico.obter(cursoId, autenticacao);
    }

    @PutMapping
    public PlanoCursoResponse gravar(@PathVariable Long cursoId, @Valid @RequestBody PlanoCursoRequest pedido, Authentication autenticacao) {
        return servico.gravar(cursoId, pedido, autenticacao);
    }
}
