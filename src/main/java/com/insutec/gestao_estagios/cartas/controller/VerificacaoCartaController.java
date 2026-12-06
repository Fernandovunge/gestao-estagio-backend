package com.insutec.gestao_estagios.cartas.controller;

import com.insutec.gestao_estagios.cartas.dto.VerificacaoCartaResponse;
import com.insutec.gestao_estagios.cartas.service.VerificacaoCartaService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Pública (sem login): qualquer entidade confirma uma carta pelo código ou pelo QR. */
@RestController
public class VerificacaoCartaController {

    private final VerificacaoCartaService servico;

    public VerificacaoCartaController(VerificacaoCartaService servico) {
        this.servico = servico;
    }

    @GetMapping("/api/publico/cartas/{codigo}")
    public VerificacaoCartaResponse verificar(@PathVariable String codigo) {
        return servico.verificar(codigo);
    }
}
