package com.insutec.gestao_estagios.competencias.controller;

import com.insutec.gestao_estagios.competencias.dto.CompetenciaResponse;
import com.insutec.gestao_estagios.competencias.service.CompetenciaService;
import com.insutec.gestao_estagios.competencias.dto.NovaCompetenciaRequest;
import com.insutec.gestao_estagios.competencias.entity.Competencia;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/competencias")
public class CompetenciaController {

    private final CompetenciaService competenciaService;

    public CompetenciaController(CompetenciaService competenciaService) {
        this.competenciaService = competenciaService;
    }

    @GetMapping
    public List<CompetenciaResponse> pesquisar(@RequestParam(required = false) String termo) {
        return competenciaService.pesquisar(termo);
    }

    /**
     * A empresa acrescenta à vaga uma competência que não encontrou no catálogo. Um nome que já existe (sem contar
     * maiúsculas, acentos e espaços) devolve a competência do catálogo, sem duplicar.
     */
    @PostMapping
    @PreAuthorize("hasRole('EMPRESA')")
    public CompetenciaResponse criar(@Valid @RequestBody NovaCompetenciaRequest pedido) {
        Competencia c = competenciaService.obterOuCriar(pedido.nome());
        return new CompetenciaResponse(c.getId(), c.getNome());
    }
}
