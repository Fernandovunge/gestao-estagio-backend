package com.insutec.gestao_estagios.identity.controller;

import com.insutec.gestao_estagios.identity.dto.MeusDadosRequest;
import com.insutec.gestao_estagios.identity.dto.MeusDadosResponse;
import com.insutec.gestao_estagios.identity.service.MeusDadosService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** "A minha conta" (spec 2026-11-21). */
@RestController
@RequestMapping("/api/conta")
@PreAuthorize("isAuthenticated()")
public class ContaController {

    private final MeusDadosService meusDados;

    public ContaController(MeusDadosService meusDados) {
        this.meusDados = meusDados;
    }

    @GetMapping("/meus-dados")
    public MeusDadosResponse obter(Authentication autor) {
        return meusDados.obter(autor);
    }

    @PutMapping("/meus-dados")
    public MeusDadosResponse gravar(@Valid @RequestBody MeusDadosRequest pedido, Authentication autor) {
        return meusDados.gravar(pedido, autor);
    }
}
