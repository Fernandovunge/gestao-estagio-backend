package com.insutec.gestao_estagios.cartas.controller;

import com.insutec.gestao_estagios.cartas.dto.MotivoCartaRequest;
import com.insutec.gestao_estagios.cartas.dto.PedidoCartaResponse;
import com.insutec.gestao_estagios.cartas.service.EmissaoCartaService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** O coordenador do curso vê, pré-visualiza, assina ou devolve as cartas dos seus cursos. */
@RestController
@RequestMapping("/api/cartas")
@PreAuthorize("hasRole('COORDENADOR_CURSO')")
public class CartaCoordenadorCursoController {

    private final EmissaoCartaService servico;

    public CartaCoordenadorCursoController(EmissaoCartaService servico) {
        this.servico = servico;
    }

    @GetMapping("/para-assinar")
    public List<PedidoCartaResponse> paraAssinar(Authentication autor) {
        return servico.paraAssinar(autor);
    }

    @GetMapping("/assinadas")
    public List<PedidoCartaResponse> assinadas(Authentication autor) {
        return servico.assinadas(autor);
    }

    @GetMapping("/{id}/pre-visualizacao")
    public ResponseEntity<byte[]> preVisualizacao(@PathVariable Long id, Authentication autor) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).body(servico.preVisualizacao(id, autor));
    }

    @PostMapping("/{id}/assinar")
    public PedidoCartaResponse assinar(@PathVariable Long id, Authentication autor) {
        return servico.assinar(id, autor);
    }

    @PostMapping("/{id}/devolver")
    public PedidoCartaResponse devolver(@PathVariable Long id, @Valid @RequestBody MotivoCartaRequest r, Authentication autor) {
        return servico.devolver(id, r.motivo(), autor);
    }
}
