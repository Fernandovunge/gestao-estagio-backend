package com.insutec.gestao_estagios.estagios.controller;

import com.insutec.gestao_estagios.estagios.dto.AplicarModeloRequest;
import com.insutec.gestao_estagios.estagios.dto.AtividadeResponse;
import com.insutec.gestao_estagios.estagios.dto.PlanoRequest;
import com.insutec.gestao_estagios.estagios.service.PlanoEstagioService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Plano de atividades do estágio, entregas e decisões (spec 2026-11-15). */
@RestController
@RequestMapping("/api")
public class AtividadeController {

    private final PlanoEstagioService plano;

    public AtividadeController(PlanoEstagioService plano) {
        this.plano = plano;
    }

    @GetMapping("/estagios/{id}/atividades")
    public List<AtividadeResponse> listar(@PathVariable Long id, Authentication autor) {
        return plano.listar(id, autor);
    }

    @PutMapping("/estagios/{id}/atividades")
    @PreAuthorize("hasAnyRole('EMPRESA', 'ORIENTADOR')")
    public List<AtividadeResponse> gravar(@PathVariable Long id, @Valid @RequestBody PlanoRequest pedido,
                                          Authentication autor) {
        return plano.gravar(id, pedido, autor);
    }

    @PostMapping("/estagios/{id}/atividades/aplicar-modelo")
    @PreAuthorize("hasRole('EMPRESA')")
    public List<AtividadeResponse> aplicarModelo(@PathVariable Long id, @Valid @RequestBody AplicarModeloRequest pedido,
                                                 Authentication autor) {
        return plano.aplicarModelo(id, pedido.modeloId(), autor);
    }
}
