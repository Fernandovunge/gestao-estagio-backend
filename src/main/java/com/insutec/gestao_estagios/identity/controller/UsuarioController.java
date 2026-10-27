package com.insutec.gestao_estagios.identity.controller;

import com.insutec.gestao_estagios.identity.dto.ContaCriadaResponse;
import com.insutec.gestao_estagios.identity.dto.CriarContaRequest;
import com.insutec.gestao_estagios.identity.dto.SenhaRepostaResponse;
import com.insutec.gestao_estagios.identity.service.ContaService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {

    private final ContaService contaService;

    public UsuarioController(ContaService contaService) {
        this.contaService = contaService;
    }

    /** Cria uma conta da coordenação de estágios (papel INSTITUICAO). */
    @PostMapping("/instituicao")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ContaCriadaResponse criarContaInstituicao(
            @Valid @RequestBody CriarContaRequest request,
            Authentication autenticacao) {

        ContaService.ContaCriada criada = contaService.criarConta(new ContaService.NovaConta(
                request.nomeCompleto(), request.email(), "INSTITUICAO",
                contaService.instituicaoDoAutor(autenticacao)));

        return ContaCriadaResponse.de(criada, "INSTITUICAO");
    }

    @PostMapping("/{id}/repor-senha")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public SenhaRepostaResponse reporSenha(
            @PathVariable Long id,
            Authentication autenticacao) {

        return new SenhaRepostaResponse(id, contaService.reporSenha(id, autenticacao));
    }
}
