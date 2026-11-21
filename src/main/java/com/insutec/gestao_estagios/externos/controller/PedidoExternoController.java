package com.insutec.gestao_estagios.externos.controller;

import com.insutec.gestao_estagios.externos.dto.PedidoExternoRequest;
import com.insutec.gestao_estagios.externos.dto.PedidoExternoResponse;
import com.insutec.gestao_estagios.externos.service.PedidoExternoService;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** Pedido de estágio externo, do lado do estudante (spec 2026-11-01, Parte 2). */
@RestController
@RequestMapping("/api/estagios-externos/pedidos")
public class PedidoExternoController {

    private final PedidoExternoService servico;

    public PedidoExternoController(PedidoExternoService servico) {
        this.servico = servico;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ESTUDANTE')")
    public PedidoExternoResponse criar(@Valid @RequestPart("dados") PedidoExternoRequest dados,
                                       @RequestPart("comprovativo") MultipartFile comprovativo,
                                       @RequestPart(value = "relatorio", required = false) MultipartFile relatorio,
                                       Authentication autor) {
        return servico.criar(dados, comprovativo, relatorio, autor);
    }

    @GetMapping("/meus")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public List<PedidoExternoResponse> meus(Authentication autor) {
        return servico.meus(autor);
    }

    @GetMapping("/meus/{id}/comprovativo")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public ResponseEntity<Resource> meuComprovativo(@PathVariable Long id, Authentication autor) {
        return servico.meuComprovativo(id, autor);
    }

    @GetMapping("/meus/{id}/relatorio")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public ResponseEntity<Resource> meuRelatorio(@PathVariable Long id, Authentication autor) {
        return servico.meuRelatorio(id, autor);
    }

    @PatchMapping("/{id}/cancelar")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public PedidoExternoResponse cancelar(@PathVariable Long id, Authentication autor) {
        return servico.cancelar(id, autor);
    }
}
