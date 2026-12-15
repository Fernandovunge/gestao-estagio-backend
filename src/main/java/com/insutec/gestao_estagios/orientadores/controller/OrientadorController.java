package com.insutec.gestao_estagios.orientadores.controller;

import com.insutec.gestao_estagios.notificacao.service.EntregaCredenciais;
import com.insutec.gestao_estagios.identity.dto.ContaCriadaResponse;
import com.insutec.gestao_estagios.orientadores.dto.CriarOrientadorRequest;
import com.insutec.gestao_estagios.orientadores.dto.OrientadorResponse;
import com.insutec.gestao_estagios.orientadores.service.OrientadorService;
import com.insutec.gestao_estagios.orientadores.dto.EditarOrientadorRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orientadores")
@PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
public class OrientadorController {

    private final EntregaCredenciais entrega;

    private final OrientadorService orientadorService;

    public OrientadorController(EntregaCredenciais entrega, OrientadorService orientadorService) {
        this.entrega = entrega;
        this.orientadorService = orientadorService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ContaCriadaResponse criar(@Valid @RequestBody CriarOrientadorRequest request,
                                     Authentication autenticacao) {
        ContaCriadaResponse r = orientadorService.criar(request, autenticacao);
        return r.entregue(entrega.senha(r.email(), r.nomeCompleto(), r.senhaTemporaria()));
    }

    @GetMapping
    public Page<OrientadorResponse> listar(@RequestParam(required = false) String termo,
                                           @PageableDefault(size = 10) Pageable pageable,
                                           Authentication autenticacao) {
        return orientadorService.listar(termo, pageable, autenticacao);
    }

    @PutMapping("/{id}")
    public OrientadorResponse editar(@PathVariable Long id,
                                     @Valid @RequestBody EditarOrientadorRequest r,
                                     Authentication autor) {
        return orientadorService.editar(id, r, autor);
    }

    @PatchMapping("/{id}/ativar")
    public OrientadorResponse ativar(@PathVariable Long id, Authentication autenticacao) {
        return orientadorService.definirAtivo(id, true, autenticacao);
    }

    @PatchMapping("/{id}/desativar")
    public OrientadorResponse desativar(@PathVariable Long id, Authentication autenticacao) {
        return orientadorService.definirAtivo(id, false, autenticacao);
    }
}
