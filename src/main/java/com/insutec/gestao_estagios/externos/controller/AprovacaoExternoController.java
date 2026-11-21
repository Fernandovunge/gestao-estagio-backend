package com.insutec.gestao_estagios.externos.controller;

import com.insutec.gestao_estagios.externos.dto.AprovarRequest;
import com.insutec.gestao_estagios.externos.dto.PedidoExternoCoordResponse;
import com.insutec.gestao_estagios.externos.dto.RejeitarRequest;
import com.insutec.gestao_estagios.externos.entity.EstadoPedidoExterno;
import com.insutec.gestao_estagios.externos.service.AprovacaoExternoService;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** Pedidos de estágio externo, do lado da coordenação (spec 2026-11-01, Parte 2). */
@RestController
@RequestMapping("/api/estagios-externos/pedidos")
@PreAuthorize("hasAnyRole('INSTITUICAO','ADMIN')")
public class AprovacaoExternoController {

    private final AprovacaoExternoService servico;

    public AprovacaoExternoController(AprovacaoExternoService servico) {
        this.servico = servico;
    }

    @GetMapping
    public Page<PedidoExternoCoordResponse> listar(@RequestParam(required = false) EstadoPedidoExterno estado,
                                                   @PageableDefault(size = 20) Pageable pagina, Authentication autor) {
        return servico.listar(estado, pagina, autor);
    }

    @GetMapping("/{id}")
    public PedidoExternoCoordResponse obter(@PathVariable Long id, Authentication autor) {
        return servico.obter(id, autor);
    }

    @GetMapping("/{id}/comprovativo")
    public ResponseEntity<Resource> comprovativo(@PathVariable Long id, Authentication autor) {
        return servico.comprovativo(id, autor);
    }

    @GetMapping("/{id}/relatorio")
    public ResponseEntity<Resource> relatorio(@PathVariable Long id, Authentication autor) {
        return servico.relatorio(id, autor);
    }

    @PostMapping("/{id}/aprovar")
    public PedidoExternoCoordResponse aprovar(@PathVariable Long id, @Valid @RequestBody AprovarRequest r,
                                              Authentication autor) {
        return servico.aprovar(id, r.orientadorId(), autor);
    }

    @PostMapping("/{id}/rejeitar")
    public PedidoExternoCoordResponse rejeitar(@PathVariable Long id, @Valid @RequestBody RejeitarRequest r,
                                               Authentication autor) {
        return servico.rejeitar(id, r.motivo(), autor);
    }
}
