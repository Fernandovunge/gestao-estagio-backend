package com.insutec.gestao_estagios.instituicao.controller;

import com.insutec.gestao_estagios.instituicao.dto.DefinicoesInstituicao;
import com.insutec.gestao_estagios.instituicao.service.DefinicoesService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/instituicao/definicoes")
public class DefinicoesController {

    private final DefinicoesService servico;

    public DefinicoesController(DefinicoesService servico) {
        this.servico = servico;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public DefinicoesInstituicao ler(Authentication autor) {
        return servico.ler(autor);
    }

    @PutMapping
    @PreAuthorize("hasRole('INSTITUICAO')")
    public DefinicoesInstituicao guardar(@Valid @RequestBody DefinicoesInstituicao pedido, Authentication autor) {
        return servico.guardar(pedido, autor);
    }
}
