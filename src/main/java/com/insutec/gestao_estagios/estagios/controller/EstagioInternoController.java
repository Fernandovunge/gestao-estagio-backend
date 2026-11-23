package com.insutec.gestao_estagios.estagios.controller;

import com.insutec.gestao_estagios.estagios.dto.EstagioResponse;
import com.insutec.gestao_estagios.estagios.dto.NovoInternoRequest;
import com.insutec.gestao_estagios.estagios.dto.PrevisaoInternoRequest;
import com.insutec.gestao_estagios.estagios.dto.PrevisaoInternoResponse;
import com.insutec.gestao_estagios.estagios.service.EstagioInternoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** Estágio interno (spec 2026-11-23): a coordenação prevê a data de fim e cria o estágio. */
@RestController
@RequestMapping("/api/estagios/internos")
@PreAuthorize("hasRole('INSTITUICAO')")
public class EstagioInternoController {

    private final EstagioInternoService servico;

    public EstagioInternoController(EstagioInternoService servico) {
        this.servico = servico;
    }

    @PostMapping("/previsao")
    public PrevisaoInternoResponse previsao(@Valid @RequestBody PrevisaoInternoRequest pedido, Authentication autenticacao) {
        return servico.previsao(pedido, autenticacao);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EstagioResponse criar(@Valid @RequestBody NovoInternoRequest pedido, Authentication autenticacao) {
        return servico.criar(pedido, autenticacao);
    }
}
