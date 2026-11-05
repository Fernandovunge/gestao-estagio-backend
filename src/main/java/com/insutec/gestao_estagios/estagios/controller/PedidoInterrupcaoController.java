package com.insutec.gestao_estagios.estagios.controller;

import com.insutec.gestao_estagios.estagios.dto.PedidoFilaResponse;
import com.insutec.gestao_estagios.estagios.dto.PedidoInterrupcaoResponse;
import com.insutec.gestao_estagios.estagios.entity.EstadoPedido;
import com.insutec.gestao_estagios.estagios.dto.RespostaRequest;
import com.insutec.gestao_estagios.estagios.service.InterrupcaoService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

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

    /** Fila da coordenação; sem estado devolve todos. */
    @GetMapping
    public List<PedidoFilaResponse> fila(@RequestParam(required = false) EstadoPedido estado, Authentication autor) {
        return interrupcao.fila(estado, autor);
    }
}
