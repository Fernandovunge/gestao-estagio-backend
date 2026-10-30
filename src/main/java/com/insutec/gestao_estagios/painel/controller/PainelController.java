package com.insutec.gestao_estagios.painel.controller;

import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse;
import com.insutec.gestao_estagios.painel.service.PainelCoordenacaoService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/painel")
public class PainelController {

    private final PainelCoordenacaoService coordenacao;

    public PainelController(PainelCoordenacaoService coordenacao) {
        this.coordenacao = coordenacao;
    }

    @GetMapping("/coordenacao")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public PainelCoordenacaoResponse coordenacao(Authentication autor) {
        return coordenacao.resumo(autor);
    }
}
