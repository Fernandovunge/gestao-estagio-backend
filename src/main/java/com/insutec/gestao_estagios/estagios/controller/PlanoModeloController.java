package com.insutec.gestao_estagios.estagios.controller;

import com.insutec.gestao_estagios.estagios.dto.PlanoModeloRequest;
import com.insutec.gestao_estagios.estagios.dto.PlanoModeloResponse;
import com.insutec.gestao_estagios.estagios.service.PlanoModeloService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Modelos de plano de atividades da empresa. */
@RestController
@RequestMapping("/api/planos-modelo")
@PreAuthorize("hasRole('EMPRESA')")
public class PlanoModeloController {

    private final PlanoModeloService servico;

    public PlanoModeloController(PlanoModeloService servico) {
        this.servico = servico;
    }

    @GetMapping
    public List<PlanoModeloResponse> listar(@RequestParam(required = false) Boolean ativo, Authentication autor) {
        return servico.listar(ativo, autor);
    }

    @GetMapping("/{id}")
    public PlanoModeloResponse obter(@PathVariable Long id, Authentication autor) {
        return servico.obter(id, autor);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PlanoModeloResponse criar(@Valid @RequestBody PlanoModeloRequest pedido, Authentication autor) {
        return servico.criar(pedido, autor);
    }

    @PutMapping("/{id}")
    public PlanoModeloResponse atualizar(@PathVariable Long id, @Valid @RequestBody PlanoModeloRequest pedido,
                                         Authentication autor) {
        return servico.atualizar(id, pedido, autor);
    }

    @PostMapping("/{id}/ativar")
    public PlanoModeloResponse ativar(@PathVariable Long id, Authentication autor) {
        return servico.ativar(id, autor);
    }

    @PostMapping("/{id}/desativar")
    public PlanoModeloResponse desativar(@PathVariable Long id, Authentication autor) {
        return servico.desativar(id, autor);
    }
}
