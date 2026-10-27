
package com.insutec.gestao_estagios.estudantes.controller;

import com.insutec.gestao_estagios.estudantes.dto.AtualizarEstudanteRequest;
import com.insutec.gestao_estagios.estudantes.dto.CompetenciaNivelResponse;
import com.insutec.gestao_estagios.estudantes.dto.SubstituirCompetenciasRequest;
import com.insutec.gestao_estagios.estudantes.dto.EstudanteRegistadoResponse;
import com.insutec.gestao_estagios.estudantes.dto.EstudanteResponse;
import com.insutec.gestao_estagios.estudantes.dto.ResgistroEstudanteRequest;
import com.insutec.gestao_estagios.estudantes.service.EstudanteCompetenciaService;
import com.insutec.gestao_estagios.estudantes.service.EstudanteService;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/estudantes")
public class EstudanteController {

    private final EstudanteService estudanteService;
    private final EstudanteCompetenciaService competenciaService;

    public EstudanteController(EstudanteService estudanteService,
                               EstudanteCompetenciaService competenciaService) {
        this.estudanteService = estudanteService;
        this.competenciaService = competenciaService;
    }

    // =========================================================
    // Área do próprio estudante (/me)
    // =========================================================

    /** Substitui a lista de competências do estudante autenticado. */
    @PreAuthorize("hasRole('ESTUDANTE')")
    @PutMapping("/me/competencias")
    public List<CompetenciaNivelResponse> substituirCompetencias(
            @Valid @RequestBody SubstituirCompetenciasRequest request,
            Authentication autenticacao) {
        return competenciaService.substituirMinhas(autenticacao, request.competencias());
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    @PostMapping
    public ResponseEntity<EstudanteRegistadoResponse> registarEstudante(
            @Valid @RequestBody ResgistroEstudanteRequest request,
            Authentication autenticacao) {
        EstudanteRegistadoResponse resposta =
                estudanteService.registarEstudante(request, autenticacao);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(resposta);
    }

    /**
     * Atualizar nome, email, curso e ano curricular.
     */
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    @PutMapping("/{id}")
    public EstudanteResponse atualizarEstudante(
            @PathVariable Long id,
            @Valid @RequestBody AtualizarEstudanteRequest request) {
        return estudanteService.atualizarEstudante(id, request);
    }

    /**
     * Listar estudantes com paginação.
     */
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    @GetMapping
    public ResponseEntity<Page<EstudanteResponse>> listarEstudantes(
            @PageableDefault(size = 10, sort = "numeroEstudante")
            Pageable pageable) {

        Page<EstudanteResponse> resposta =
                estudanteService.listarEstudantes(pageable);

        return ResponseEntity.ok(resposta);
    }

    /**
     * Consultar um estudante pelo identificador interno.
     */
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    @GetMapping("/{id}")
    public ResponseEntity<EstudanteResponse> obterEstudantePorId(
            @PathVariable Long id) {

        EstudanteResponse resposta =
                estudanteService.obterPorId(id);

        return ResponseEntity.ok(resposta);
    }

    /**
     * Pesquisar estudantes por número, nome ou e-mail.
     */
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    @GetMapping("/pesquisar")
    public ResponseEntity<Page<EstudanteResponse>> pesquisarEstudantes(
            @RequestParam String termo,
            @PageableDefault(size = 10, sort = "numeroEstudante")
            Pageable pageable) {

        Page<EstudanteResponse> resposta =
                estudanteService.pesquisarEstudantes(termo, pageable);

        return ResponseEntity.ok(resposta);
    }
    /**
     * Activar a conta de um estudante.
     */
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    @PatchMapping("/{id}/ativar")
    public ResponseEntity<EstudanteResponse> ativarConta(
            @PathVariable Long id) {

        EstudanteResponse resposta =
                estudanteService.ativarConta(id);

        return ResponseEntity.ok(resposta);
    }

    /**
     * Desactivar a conta de um estudante.
     */
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    @PatchMapping("/{id}/desativar")
    public ResponseEntity<EstudanteResponse> desativarConta(
            @PathVariable Long id) {

        EstudanteResponse resposta =
                estudanteService.desativarConta(id);

        return ResponseEntity.ok(resposta);
    }
}
