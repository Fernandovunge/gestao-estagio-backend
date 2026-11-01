package com.insutec.gestao_estagios.vagas.controller;


import com.insutec.gestao_estagios.estudantes.dto.CursoResumo;
import com.insutec.gestao_estagios.vagas.dto.RegistrarVagaRequest;
import com.insutec.gestao_estagios.vagas.dto.SubstituirCursosAlvoRequest;
import com.insutec.gestao_estagios.vagas.dto.SubstituirVagaCompetenciasRequest;
import com.insutec.gestao_estagios.vagas.dto.VagaCompetenciaResponse;
import com.insutec.gestao_estagios.vagas.service.VagaRequisitosService;
import com.insutec.gestao_estagios.vagas.dto.VagaResponse;
import com.insutec.gestao_estagios.vagas.service.VagaService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/vagas")
public class VagaController {

    private final VagaService vagaService;
    private final VagaRequisitosService requisitosService;
    /** Com um estágio externo, o estudante não vê as vagas. */
    private final com.insutec.gestao_estagios.externos.service.EstagioExternoAtivo externo;

    public VagaController(VagaService vagaService, VagaRequisitosService requisitosService,
                          com.insutec.gestao_estagios.externos.service.EstagioExternoAtivo externo) {
        this.externo = externo;
        this.vagaService = vagaService;
        this.requisitosService = requisitosService;
    }

    @PutMapping("/{id}/competencias")
    @PreAuthorize("hasRole('EMPRESA')")
    public List<VagaCompetenciaResponse> substituirCompetencias(
            @PathVariable Long id,
            @Valid @RequestBody SubstituirVagaCompetenciasRequest pedido,
            Authentication autenticacao) {
        return requisitosService.substituirCompetencias(id, pedido, autenticacao);
    }

    @PutMapping("/{id}/cursos-alvo")
    @PreAuthorize("hasRole('EMPRESA')")
    public List<CursoResumo> substituirCursosAlvo(
            @PathVariable Long id,
            @Valid @RequestBody SubstituirCursosAlvoRequest pedido,
            Authentication autenticacao) {
        return requisitosService.substituirCursosAlvo(id, pedido, autenticacao);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('EMPRESA')")
    public VagaResponse registarVaga(
            @Valid @RequestBody RegistrarVagaRequest request,
            Authentication autenticacao
    ) {
        return vagaService.registarVaga(request, autenticacao);
    }

    @PatchMapping("/{id}/publicar")
    @PreAuthorize("hasRole('EMPRESA')")
    public VagaResponse publicarVaga(
            @PathVariable Long id,
            Authentication autenticacao
    ) {
        return vagaService.publicarVaga(id, autenticacao);
    }

    @PatchMapping("/{id}/encerrar")
    @PreAuthorize("hasRole('EMPRESA')")
    public VagaResponse encerrarVaga(
            @PathVariable Long id,
            Authentication autenticacao
    ) {
        return vagaService.encerrarVaga(id, autenticacao);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ESTUDANTE', 'EMPRESA', 'INSTITUICAO', 'ADMIN')")
    public Page<VagaResponse> listarVagasPublicadas(Pageable pageable, Authentication autenticacao) {
        externo.exigirSemExternoSeEstudante(autenticacao);
        return vagaService.listarVagasPublicadas(pageable);
    }

    @GetMapping("/minhas")
    @PreAuthorize("hasRole('EMPRESA')")
    public Page<VagaResponse> listarMinhasVagas(
            Authentication autenticacao,
            Pageable pageable
    ) {
        return vagaService.listarMinhasVagas(autenticacao, pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ESTUDANTE', 'EMPRESA', 'INSTITUICAO', 'ADMIN')")
    public VagaResponse obterVagaPublicada(@PathVariable Long id, Authentication autenticacao) {
        externo.exigirSemExternoSeEstudante(autenticacao);
        return vagaService.obterVagaPublicada(id);
    }
}