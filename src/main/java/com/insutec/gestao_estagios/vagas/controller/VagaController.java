package com.insutec.gestao_estagios.vagas.controller;


import com.insutec.gestao_estagios.vagas.dto.RegistrarVagaRequest;
import com.insutec.gestao_estagios.vagas.dto.VagaResponse;
import com.insutec.gestao_estagios.vagas.service.VagaService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/vagas")
public class VagaController {

    private final VagaService vagaService;

    public VagaController(VagaService vagaService) {
        this.vagaService = vagaService;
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
    public Page<VagaResponse> listarVagasPublicadas(Pageable pageable) {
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
    public VagaResponse obterVagaPublicada(@PathVariable Long id) {
        return vagaService.obterVagaPublicada(id);
    }
}