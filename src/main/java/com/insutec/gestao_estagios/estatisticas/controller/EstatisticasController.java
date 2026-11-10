package com.insutec.gestao_estagios.estatisticas.controller;

import com.insutec.gestao_estagios.estatisticas.dto.EstatisticasAnoResponse;
import com.insutec.gestao_estagios.estatisticas.service.EstatisticasService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Estatísticas do ano letivo (Fase 7 A). Só leitura. */
@RestController
@RequestMapping("/api/estatisticas")
public class EstatisticasController {

    private final EstatisticasService servico;

    public EstatisticasController(EstatisticasService servico) {
        this.servico = servico;
    }

    /** Sem {@code anoLetivoId}: o ano ativo da instituição de quem pede. */
    @GetMapping("/coordenacao")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
    public EstatisticasAnoResponse coordenacao(@RequestParam(required = false) Long anoLetivoId, Authentication autor) {
        return servico.doAno(anoLetivoId, autor);
    }
}
