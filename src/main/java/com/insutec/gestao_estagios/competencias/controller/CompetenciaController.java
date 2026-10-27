package com.insutec.gestao_estagios.competencias.controller;

import com.insutec.gestao_estagios.competencias.dto.CompetenciaResponse;
import com.insutec.gestao_estagios.competencias.service.CompetenciaService;
import org.springframework.web.bind.annotation.GetMapping;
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
}
