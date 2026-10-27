package com.insutec.gestao_estagios.ia.controller;

import com.insutec.gestao_estagios.ia.dto.EstadoIaResponse;
import com.insutec.gestao_estagios.ia.dto.RecalculoResponse;
import com.insutec.gestao_estagios.ia.servico.EstadoIaService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ia")
public class IaController {

    private final EstadoIaService servico;

    public IaController(EstadoIaService servico) {
        this.servico = servico;
    }

    @GetMapping("/estado")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public EstadoIaResponse estado() {
        return servico.estado();
    }

    /** Marca todos os vetores para recalcular (ex.: depois de trocar de modelo). */
    @PostMapping("/recalcular")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasRole('ADMIN')")
    public RecalculoResponse recalcular() {
        return servico.recalcular();
    }
}
