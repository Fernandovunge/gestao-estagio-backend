package com.insutec.gestao_estagios.supervisores.controller;

import com.insutec.gestao_estagios.notificacao.service.EntregaCredenciais;
import com.insutec.gestao_estagios.identity.dto.ContaCriadaResponse;
import com.insutec.gestao_estagios.identity.dto.SenhaRepostaResponse;
import com.insutec.gestao_estagios.supervisores.dto.CriarSupervisorRequest;
import com.insutec.gestao_estagios.supervisores.dto.SupervisorResponse;
import com.insutec.gestao_estagios.supervisores.service.SupervisorService;
import com.insutec.gestao_estagios.supervisores.dto.EditarSupervisorRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/empresas/me/supervisores")
@PreAuthorize("hasRole('EMPRESA')")
public class SupervisorController {

    private final EntregaCredenciais entrega;

    private final SupervisorService supervisorService;

    public SupervisorController(EntregaCredenciais entrega, SupervisorService supervisorService) {
        this.entrega = entrega;
        this.supervisorService = supervisorService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ContaCriadaResponse criar(@Valid @RequestBody CriarSupervisorRequest request,
                                     Authentication autenticacao) {
        ContaCriadaResponse r = supervisorService.criar(request, autenticacao);
        return r.entregue(entrega.senha(r.email(), r.nomeCompleto(), r.senhaTemporaria()));
    }

    @GetMapping
    public Page<SupervisorResponse> listar(@PageableDefault(size = 10) Pageable pageable,
                                           Authentication autenticacao) {
        return supervisorService.listar(autenticacao, pageable);
    }

    @PutMapping("/{id}")
    public SupervisorResponse editar(@PathVariable Long id,
                                     @Valid @RequestBody EditarSupervisorRequest r,
                                     Authentication autor) {
        return supervisorService.editar(id, r, autor);
    }

    @PatchMapping("/{id}/ativar")
    public SupervisorResponse ativar(@PathVariable Long id, Authentication autenticacao) {
        return supervisorService.definirAtivo(id, true, autenticacao);
    }

    @PatchMapping("/{id}/desativar")
    public SupervisorResponse desativar(@PathVariable Long id, Authentication autenticacao) {
        return supervisorService.definirAtivo(id, false, autenticacao);
    }

    @PostMapping("/{id}/repor-senha")
    public SenhaRepostaResponse reporSenha(@PathVariable Long id, Authentication autenticacao) {
        SenhaRepostaResponse r = supervisorService.reporSenha(id, autenticacao);
        return r.entregue(entrega.senhaReposta(r.usuarioId(), r.senhaTemporaria()));
    }
}
