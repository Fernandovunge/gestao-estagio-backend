package com.insutec.gestao_estagios.estagios.controller;

import com.insutec.gestao_estagios.estagios.dto.ObservacaoRequest;
import com.insutec.gestao_estagios.estagios.dto.ObservacaoResponse;
import com.insutec.gestao_estagios.estagios.service.ObservacaoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Observações do orientador (spec da Fase 4, §6). */
@RestController
@RequestMapping("/api")
public class ObservacaoController {

    private final ObservacaoService observacoes;

    public ObservacaoController(ObservacaoService observacoes) {
        this.observacoes = observacoes;
    }

    @GetMapping("/estagios/{id}/observacoes")
    @PreAuthorize(EstagioController.TODOS)
    public List<ObservacaoResponse> listar(@PathVariable Long id, @RequestParam(required = false) Long registoId,
                                           Authentication autor) {
        return observacoes.listar(id, registoId, autor);
    }

    @PostMapping("/estagios/{id}/observacoes")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ORIENTADOR')")
    public ObservacaoResponse criar(@PathVariable Long id, @Valid @RequestBody ObservacaoRequest pedido,
                                    Authentication autor) {
        return observacoes.criar(id, pedido, autor);
    }

    @PutMapping("/observacoes/{id}")
    @PreAuthorize("hasRole('ORIENTADOR')")
    public ObservacaoResponse editar(@PathVariable Long id, @Valid @RequestBody ObservacaoRequest pedido,
                                     Authentication autor) {
        return observacoes.editar(id, pedido, autor);
    }

    @DeleteMapping("/observacoes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ORIENTADOR')")
    public void apagar(@PathVariable Long id, Authentication autor) {
        observacoes.apagar(id, autor);
    }
}
