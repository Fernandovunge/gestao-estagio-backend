package com.insutec.gestao_estagios.vagas.controller;


import com.insutec.gestao_estagios.estudantes.dto.CursoResumo;
import com.insutec.gestao_estagios.vagas.dto.DefinirPlanoBaseRequest;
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
    private final com.insutec.gestao_estagios.vagas.service.EdicaoVagaService edicao;
    /** Com um estágio externo, o estudante não vê as vagas. */
    private final com.insutec.gestao_estagios.externos.service.EstagioExternoAtivo externo;

    private final com.insutec.gestao_estagios.vagas.service.PlanoBaseVaga planoBase;

    public VagaController(VagaService vagaService, VagaRequisitosService requisitosService,
                          com.insutec.gestao_estagios.externos.service.EstagioExternoAtivo externo,
                          com.insutec.gestao_estagios.vagas.service.EdicaoVagaService edicao, com.insutec.gestao_estagios.vagas.service.PlanoBaseVaga planoBase) {
        this.externo = externo;
        this.edicao = edicao;
        this.planoBase = planoBase;
        this.vagaService = vagaService;
        this.requisitosService = requisitosService;
    }

    /** Plano Base mostrado aos candidatos (spec 2026-11-16 §3). */
    @PutMapping("/{id}/plano-base")
    @PreAuthorize("hasRole('EMPRESA')")
    public VagaResponse definirPlanoBase(@PathVariable Long id, @RequestBody DefinirPlanoBaseRequest pedido,
                                         Authentication autenticacao) {
        return planoBase.definir(id, pedido.planoModeloId(), pedido.confirmarCriticas(), autenticacao);
    }

    @PutMapping("/{id}/competencias")
    @PreAuthorize("hasRole('EMPRESA')")
    public List<VagaCompetenciaResponse> substituirCompetencias(
            @PathVariable Long id,
            @Valid @RequestBody SubstituirVagaCompetenciasRequest pedido,
            @RequestParam(defaultValue = "false") boolean confirmarCriticas,
            Authentication autenticacao) {
        return requisitosService.substituirCompetencias(id, pedido, confirmarCriticas, autenticacao);
    }

    @PutMapping("/{id}/cursos-alvo")
    @PreAuthorize("hasRole('EMPRESA')")
    public List<CursoResumo> substituirCursosAlvo(
            @PathVariable Long id,
            @Valid @RequestBody SubstituirCursosAlvoRequest pedido,
            @RequestParam(defaultValue = "false") boolean confirmarCriticas,
            Authentication autenticacao) {
        return requisitosService.substituirCursosAlvo(id, pedido, confirmarCriticas, autenticacao);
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
            @RequestParam(required = false) com.insutec.gestao_estagios.vagas.entity.EstadoVaga estado,
            Pageable pageable
    ) {
        return vagaService.listarMinhasVagas(autenticacao, estado, pageable);
    }

    /** A vaga da própria empresa, em qualquer estado (para editar um rascunho). */
    @GetMapping("/minhas/{id}")
    @PreAuthorize("hasRole('EMPRESA')")
    public VagaResponse obterMinha(@PathVariable Long id, Authentication autenticacao) {
        return edicao.obterMinha(id, autenticacao);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('EMPRESA')")
    public VagaResponse editar(@PathVariable Long id,
                               @Valid @RequestBody com.insutec.gestao_estagios.vagas.dto.EditarVagaRequest pedido,
                               Authentication autenticacao) {
        return edicao.editar(id, pedido, autenticacao);
    }

    @GetMapping("/{id}/alteracoes")
    @PreAuthorize("hasRole('EMPRESA')")
    public List<com.insutec.gestao_estagios.vagas.dto.VagaAlteracaoResponse> alteracoes(@PathVariable Long id,
                                                                                        Authentication autenticacao) {
        return edicao.alteracoes(id, autenticacao);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ESTUDANTE', 'EMPRESA', 'INSTITUICAO', 'ADMIN')")
    public VagaResponse obterVagaPublicada(@PathVariable Long id, Authentication autenticacao) {
        externo.exigirSemExternoSeEstudante(autenticacao);
        return vagaService.obterVagaPublicada(id);
    }
}