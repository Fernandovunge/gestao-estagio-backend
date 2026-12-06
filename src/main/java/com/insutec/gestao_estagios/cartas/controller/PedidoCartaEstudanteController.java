package com.insutec.gestao_estagios.cartas.controller;

import com.insutec.gestao_estagios.cartas.dto.PedidoCartaRequest;
import com.insutec.gestao_estagios.cartas.dto.PedidoCartaResponse;
import com.insutec.gestao_estagios.cartas.service.PedidoCartaService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** O estudante pede, vê e cancela as suas cartas de estágio. */
@RestController
@RequestMapping("/api/cartas")
@PreAuthorize("hasRole('ESTUDANTE')")
public class PedidoCartaEstudanteController {

    private final PedidoCartaService servico;

    public PedidoCartaEstudanteController(PedidoCartaService servico) {
        this.servico = servico;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PedidoCartaResponse pedir(@Valid @RequestBody PedidoCartaRequest r, Authentication autor) {
        return servico.pedir(r, autor);
    }

    @GetMapping("/minhas")
    public List<PedidoCartaResponse> minhas(Authentication autor) {
        return servico.minhas(autor);
    }

    @PostMapping("/{id}/cancelar")
    public PedidoCartaResponse cancelar(@PathVariable Long id, Authentication autor) {
        return servico.cancelar(id, autor);
    }
}
