package com.insutec.gestao_estagios.estagios.controller;

import com.insutec.gestao_estagios.estagios.dto.PedidoInterrupcaoResponse;
import com.insutec.gestao_estagios.estagios.dto.RespostaRequest;
import com.insutec.gestao_estagios.estagios.service.InterrupcaoService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** Resposta da coordenação a pedidos de interrupção. */
@RestController
@RequestMapping("/api/pedidos-interrupcao")
@PreAuthorize("hasRole('INSTITUICAO')")
public class PedidoInterrupcaoController {

    private final InterrupcaoService interrupcao;

    public PedidoInterrupcaoController(InterrupcaoService interrupcao) {
        this.interrupcao = interrupcao;
    }

    @PostMapping("/{id}/aceitar")
    public PedidoInterrupcaoResponse aceitar(@PathVariable Long id,
                                             @Valid @RequestBody(required = false) RespostaRequest pedido,
                                             Authentication autor) {
        return interrupcao.aceitar(id, pedido, autor);
    }

    @PostMapping("/{id}/recusar")
    public PedidoInterrupcaoResponse recusar(@PathVariable Long id, @Valid @RequestBody RespostaRequest pedido,
                                             Authentication autor) {
        return interrupcao.recusar(id, pedido, autor);
    }
}
