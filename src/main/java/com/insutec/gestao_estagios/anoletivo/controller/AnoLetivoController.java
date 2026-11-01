package com.insutec.gestao_estagios.anoletivo.controller;

import com.insutec.gestao_estagios.anoletivo.dto.AnoLetivoRequest;
import com.insutec.gestao_estagios.anoletivo.dto.AnoLetivoResponse;
import com.insutec.gestao_estagios.anoletivo.service.AnoLetivoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/anos-letivos")
@PreAuthorize("hasAnyRole('ADMIN', 'INSTITUICAO')")
public class AnoLetivoController {

    private final AnoLetivoService servico;

    public AnoLetivoController(AnoLetivoService servico) {
        this.servico = servico;
    }

    @GetMapping
    public List<AnoLetivoResponse> listar(Authentication autor) {
        return servico.listar(autor);
    }

    @GetMapping("/atual")
    public AnoLetivoResponse atual(Authentication autor) {
        return servico.atual(autor);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AnoLetivoResponse criar(@Valid @RequestBody AnoLetivoRequest pedido, Authentication autor) {
        return servico.criar(pedido, autor);
    }

    @PutMapping("/{id}")
    public AnoLetivoResponse atualizar(@PathVariable Long id, @Valid @RequestBody AnoLetivoRequest pedido,
                                       Authentication autor) {
        return servico.atualizar(id, pedido, autor);
    }

    @PatchMapping("/{id}/ativar")
    public AnoLetivoResponse ativar(@PathVariable Long id, Authentication autor) {
        return servico.ativar(id, autor);
    }
}
