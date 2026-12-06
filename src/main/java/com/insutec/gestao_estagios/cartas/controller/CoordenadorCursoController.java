package com.insutec.gestao_estagios.cartas.controller;

import com.insutec.gestao_estagios.cartas.dto.CoordenadorCursoRequest;
import com.insutec.gestao_estagios.cartas.dto.CoordenadorCursoResponse;
import com.insutec.gestao_estagios.cartas.dto.EditarCoordenadorCursoRequest;
import com.insutec.gestao_estagios.cartas.service.CoordenadorCursoService;
import com.insutec.gestao_estagios.identity.dto.ContaCriadaResponse;
import com.insutec.gestao_estagios.notificacao.service.EntregaCredenciais;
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

/** Coordenadores de curso: a Coordenação de Estágios gere as contas; cada coordenador gere a sua assinatura. */
@RestController
public class CoordenadorCursoController {

    private final CoordenadorCursoService servico;
    private final EntregaCredenciais entrega;

    public CoordenadorCursoController(CoordenadorCursoService servico, EntregaCredenciais entrega) {
        this.servico = servico;
        this.entrega = entrega;
    }

    @PostMapping("/api/coordenadores-curso")
    @PreAuthorize("hasRole('INSTITUICAO')")
    @ResponseStatus(HttpStatus.CREATED)
    public ContaCriadaResponse criar(@Valid @RequestBody CoordenadorCursoRequest r, Authentication autor) {
        ContaCriadaResponse c = servico.criar(r, autor);
        return c.entregue(entrega.senha(c.email(), c.nomeCompleto(), c.senhaTemporaria()));
    }

    @GetMapping("/api/coordenadores-curso")
    @PreAuthorize("hasRole('INSTITUICAO')")
    public List<CoordenadorCursoResponse> listar(Authentication autor) {
        return servico.listar(autor);
    }

    @PutMapping("/api/coordenadores-curso/{id}")
    @PreAuthorize("hasRole('INSTITUICAO')")
    public CoordenadorCursoResponse editar(@PathVariable Long id, @Valid @RequestBody EditarCoordenadorCursoRequest r, Authentication autor) {
        return servico.editar(id, r, autor);
    }

    @PatchMapping("/api/coordenadores-curso/{id}/ativar")
    @PreAuthorize("hasRole('INSTITUICAO')")
    public CoordenadorCursoResponse ativar(@PathVariable Long id, Authentication autor) {
        return servico.definirAtivo(id, true, autor);
    }

    @PatchMapping("/api/coordenadores-curso/{id}/desativar")
    @PreAuthorize("hasRole('INSTITUICAO')")
    public CoordenadorCursoResponse desativar(@PathVariable Long id, Authentication autor) {
        return servico.definirAtivo(id, false, autor);
    }

    @GetMapping("/api/coordenador-curso/me")
    @PreAuthorize("hasRole('COORDENADOR_CURSO')")
    public CoordenadorCursoResponse me(Authentication autor) {
        return servico.me(autor);
    }

    @PutMapping(value = "/api/coordenador-curso/assinatura", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('COORDENADOR_CURSO')")
    public CoordenadorCursoResponse guardarAssinatura(@RequestParam("ficheiro") MultipartFile ficheiro, Authentication autor) {
        return servico.guardarAssinatura(ficheiro, autor);
    }

    @GetMapping("/api/coordenador-curso/assinatura")
    @PreAuthorize("hasRole('COORDENADOR_CURSO')")
    public ResponseEntity<Resource> assinatura(Authentication autor) {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(servico.assinatura(autor));
    }
}
