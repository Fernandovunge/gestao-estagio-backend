package com.insutec.gestao_estagios.cartas.controller;

import com.insutec.gestao_estagios.cartas.service.EmissaoCartaService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** O PDF de uma carta emitida (ou anulada): para o estudante dono, a coordenação e o coordenador do curso. */
@RestController
public class CartaPdfController {

    private final EmissaoCartaService servico;

    public CartaPdfController(EmissaoCartaService servico) {
        this.servico = servico;
    }

    @GetMapping("/api/cartas/{id}/pdf")
    @PreAuthorize("hasAnyRole('ESTUDANTE', 'INSTITUICAO', 'COORDENADOR_CURSO')")
    public ResponseEntity<byte[]> pdf(@PathVariable Long id, Authentication autor) {
        return servico.pdf(id, autor);
    }
}
