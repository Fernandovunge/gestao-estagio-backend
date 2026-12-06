package com.insutec.gestao_estagios.cartas.controller;

import com.insutec.gestao_estagios.cartas.dto.MotivoCartaRequest;
import com.insutec.gestao_estagios.cartas.dto.PedidoCartaResponse;
import com.insutec.gestao_estagios.cartas.dto.TriarCartaRequest;
import com.insutec.gestao_estagios.cartas.entity.EstadoCarta;
import com.insutec.gestao_estagios.cartas.service.PedidoCartaService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** A Coordenação de Estágios faz a triagem dos pedidos de carta (e, na Task 4, anula as emitidas). */
@RestController
@RequestMapping("/api/cartas")
@PreAuthorize("hasRole('INSTITUICAO')")
public class PedidoCartaCoordenacaoController {

    private final PedidoCartaService servico;
    private final com.insutec.gestao_estagios.cartas.service.EmissaoCartaService emissao;

    public PedidoCartaCoordenacaoController(PedidoCartaService servico, com.insutec.gestao_estagios.cartas.service.EmissaoCartaService emissao) {
        this.servico = servico;
        this.emissao = emissao;
    }

    @GetMapping
    public Page<PedidoCartaResponse> listar(@RequestParam(required = false) EstadoCarta estado, @PageableDefault(size = 20) Pageable pageable,
                                            Authentication autor) {
        return servico.listar(estado, pageable, autor);
    }

    @PostMapping("/{id}/triar")
    public PedidoCartaResponse triar(@PathVariable Long id, @Valid @RequestBody TriarCartaRequest r, Authentication autor) {
        return servico.triar(id, r.orientadorId(), autor);
    }

    @PostMapping("/{id}/recusar")
    public PedidoCartaResponse recusar(@PathVariable Long id, @Valid @RequestBody MotivoCartaRequest r, Authentication autor) {
        return servico.recusar(id, r.motivo(), autor);
    }

    @PostMapping("/{id}/anular")
    public PedidoCartaResponse anular(@PathVariable Long id, @Valid @RequestBody MotivoCartaRequest r, Authentication autor) {
        return emissao.anular(id, r.motivo(), autor);
    }
}
