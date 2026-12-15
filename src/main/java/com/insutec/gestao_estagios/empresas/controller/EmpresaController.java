package com.insutec.gestao_estagios.empresas.controller;

import com.insutec.gestao_estagios.notificacao.service.EntregaCredenciais;
import com.insutec.gestao_estagios.empresas.dto.*;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.empresas.service.EmpresaService;
import com.insutec.gestao_estagios.identity.dto.AtivarContaRequest;
import com.insutec.gestao_estagios.empresas.dto.MinhaEmpresaRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/api/empresas")
public class EmpresaController {

    private final EntregaCredenciais entrega;

    private final EmpresaService empresaService;

    public EmpresaController(EntregaCredenciais entrega, EmpresaService empresaService) {
        this.entrega = entrega;
        this.empresaService = empresaService;
    }

    // Registo público: "autenticacao" pode vir null (utilizador anónimo).
    @PostMapping
    public ResponseEntity<EmpresaResponse> registarEmpresa(
            @Valid @RequestBody RegistrarEmpresaRequest request,
            Authentication autenticacao) {

        EmpresaResponse resposta =
                empresaService.registarEmpresa(request, autenticacao);

        return ResponseEntity.status(HttpStatus.CREATED).body(resposta);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public ResponseEntity<Page<EmpresaResponse>> listarEmpresas(
            @PageableDefault(size = 10, sort = "nome")
            Pageable pageable) {

        return ResponseEntity.ok(
                empresaService.listarEmpresas(pageable)
        );
    }

    @GetMapping("/pesquisar")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public ResponseEntity<Page<EmpresaResponse>> pesquisarEmpresas(
            @RequestParam String termo,
            @PageableDefault(size = 10, sort = "nome")
            Pageable pageable) {

        return ResponseEntity.ok(
                empresaService.pesquisarEmpresas(termo, pageable)
        );
    }

    @GetMapping("/estado/{estado}")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public ResponseEntity<Page<EmpresaResponse>> listarPorEstado(
            @PathVariable EstadoAprovacaoEmpresa estado,
            @PageableDefault(size = 10, sort = "nome")
            Pageable pageable) {

        return ResponseEntity.ok(
                empresaService.listarPorEstado(estado, pageable)
        );
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public ResponseEntity<EmpresaResponse> obterEmpresa(
            @PathVariable Long id) {

        return ResponseEntity.ok(empresaService.obterPorId(id));
    }

    /** A ficha da própria empresa (spec 2026-11-21). */
    @GetMapping("/me")
    @PreAuthorize("hasRole('EMPRESA')")
    public EmpresaResponse minha(org.springframework.security.core.Authentication autor) {
        return empresaService.minha(autor);
    }

    @PutMapping("/me")
    @PreAuthorize("hasRole('EMPRESA')")
    public EmpresaResponse editarMinha(@Valid @RequestBody MinhaEmpresaRequest r,
                                       org.springframework.security.core.Authentication autor) {
        return empresaService.editarMinha(r, autor);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public ResponseEntity<EmpresaResponse> atualizarEmpresa(
            @PathVariable Long id,
            @Valid @RequestBody AtualizarEmpresaRequest request) {

        return ResponseEntity.ok(
                empresaService.atualizarEmpresa(id, request)
        );
    }

    @PostMapping("/{id}/aprovar")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<EmpresaConviteResponse> aprovarEmpresa(
            @PathVariable Long id,
            Authentication autenticacao) {

        EmpresaConviteResponse resposta =
                empresaService.aprovarEmpresa(id, autenticacao);

        return ResponseEntity.ok(entregar(resposta));
    }


    /**
     * Gera um novo link de ativação (o anterior deixa de valer).
     */
    @PostMapping("/{id}/reenviar-convite")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<EmpresaConviteResponse> reenviarConvite(
            @PathVariable Long id) {

        return ResponseEntity.ok(entregar(empresaService.reenviarConvite(id)));
    }

    /**
     * Público: a empresa define a senha usando o token do convite.
     */
    @PostMapping("/ativar-conta")
    public ResponseEntity<Void> ativarConta(
            @Valid @RequestBody AtivarContaRequest request) {

        empresaService.ativarContaPrimeiroAcesso(request);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/rejeitar")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<EmpresaResponse> rejeitarEmpresa(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                empresaService.rejeitarEmpresa(id)
        );
    }

    @PatchMapping("/{id}/ativar")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public ResponseEntity<EmpresaResponse> ativarEmpresa(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                empresaService.ativarEmpresa(id)
        );
    }

    @PatchMapping("/{id}/desativar")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public ResponseEntity<EmpresaResponse> desativarEmpresa(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                empresaService.desativarEmpresa(id)
        );
    }

    /** Envia o link de ativação por email; só fica na resposta se o email não seguiu. */
    private EmpresaConviteResponse entregar(EmpresaConviteResponse convite) {
        if (convite.contaAtiva()) {
            return convite.entregue(entrega.aprovacao(convite.emailDestino(), convite.nomeEmpresa()));
        }
        return convite.entregue(entrega.convite(convite.emailDestino(), convite.nomeEmpresa(),
                convite.linkAtivacao(), convite.expiraEm()));
    }
}